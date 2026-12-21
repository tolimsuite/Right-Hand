package cn.tolim.righthand.application.core.upgrade.client;

import cn.hutool.core.io.FileUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.upgrade.constant.UpgradeConfigKeys;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentCheckVo;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterLastTaskVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterLogVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterStatusVo;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import java.io.File;
import java.io.RandomAccessFile;
import java.nio.charset.StandardCharsets;
import java.nio.file.AtomicMoveNotSupportedException;
import java.nio.file.FileAlreadyExistsException;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.StandardCopyOption;
import java.nio.file.attribute.PosixFilePermission;
import java.time.Instant;
import java.util.ArrayList;
import java.util.Arrays;
import java.util.EnumSet;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;
import org.springframework.web.multipart.MultipartFile;

@Slf4j
@Component
@RequiredArgsConstructor
public class UpdaterClient {

    public static final String STATUS_NOT_INSTALLED = "NOT_INSTALLED";

    public static final String STATUS_STOPPED = "STOPPED";

    public static final String STATUS_AVAILABLE = "AVAILABLE";

    public static final String STATUS_INCOMPATIBLE = "INCOMPATIBLE";

    public static final String STATUS_UNKNOWN = "UNKNOWN";

    private static final int SUPPORTED_PROTOCOL_VERSION = 3;

    private static final long MAX_CERTIFICATE_FILE_BYTES = 1024L * 1024L;

    private static final long CERTIFICATE_STAGING_TTL_SECONDS = 3600L;

    private static final long MAX_HEALTH_FILE_BYTES = 64 * 1024L;

    private static final long HEARTBEAT_STALE_MS = 60_000L;

    private static final String UPDATER_LOG_FILE_NAME = "updater.log";

    private static final int MAX_LOG_TAIL_BYTES = 64 * 1024;

    private static final int MAX_LOG_LINES = 200;

    private final ConfigService configService;

    public UpdaterStatusVo detect() {
        UpdaterStatusVo vo = new UpdaterStatusVo();
        vo.setReady(false);
        File healthFile = new File(resolveHealthFilePath());
        if (!healthFile.exists() || !healthFile.isFile()) {
            vo.setStatus(STATUS_NOT_INSTALLED);
            vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.9"));
            return vo;
        }
        if (healthFile.length() > MAX_HEALTH_FILE_BYTES) {
            vo.setStatus(STATUS_UNKNOWN);
            vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.10"));
            return vo;
        }
        try {
            String content = FileUtil.readUtf8String(healthFile);
            JSONObject health = JSONObject.parseObject(content);
            String status = health.getString("status");
            Integer protocolVersion = health.getInteger("protocolVersion");
            vo.setVersion(health.getString("version"));
            vo.setProtocolVersion(protocolVersion);
            vo.setServiceManager(StrUtil.trimToNull(health.getString("serviceManager")));
            vo.setLastTask(parseLastTask(health));
            vo.setDeploymentConfig(parseDeploymentConfig(health));
            if (Objects.equals("RUNNING", status) && isHeartbeatStale(health, healthFile)) {
                vo.setStatus(STATUS_STOPPED);
                vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.11"));
            } else if (Objects.equals("RUNNING", status)
                    && Objects.equals(protocolVersion, SUPPORTED_PROTOCOL_VERSION)) {
                vo.setStatus(STATUS_AVAILABLE);
                vo.setReady(true);
                vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.12"));
            } else if (Objects.equals("RUNNING", status)) {
                vo.setStatus(STATUS_INCOMPATIBLE);
                vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.13"));
            } else {
                vo.setStatus(STATUS_STOPPED);
                vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.14"));
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.upgrade.client.updater_client.1", healthFile.getPath()), e);
            vo.setStatus(STATUS_UNKNOWN);
            vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.15"));
        }
        return vo;
    }

    private DeploymentConfigVo parseDeploymentConfig(JSONObject health) {
        JSONObject configuration = health.getJSONObject("configuration");
        if (Objects.isNull(configuration)) {
            return null;
        }
        DeploymentConfigVo vo = new DeploymentConfigVo();
        vo.setMode(StrUtil.trimToNull(configuration.getString("mode")));
        vo.setConfigPath(StrUtil.trimToNull(configuration.getString("configPath")));
        vo.setDefaultConfigPath(StrUtil.trimToNull(configuration.getString("defaultConfigPath")));
        vo.setAllowedConfigRoot(StrUtil.trimToNull(configuration.getString("allowedConfigRoot")));
        Map<String, String> values = new HashMap<>();
        JSONObject valueObject = configuration.getJSONObject("values");
        if (Objects.nonNull(valueObject)) {
            valueObject.forEach((key, value) -> values.put(key, Objects.toString(value, "")));
        }
        vo.setValues(values);
        List<String> configuredSecrets = configuration.getList("configuredSecrets", String.class);
        vo.setConfiguredSecrets(Objects.isNull(configuredSecrets) ? List.of() : configuredSecrets);
        return vo;
    }

    public JSONObject readVersionBackups() {
        Path file =
                Path.of(resolveHealthFilePath()).toAbsolutePath().normalize().resolveSibling("version-backups.json");
        try {
            if (Files.isRegularFile(file)) {
                return JSONObject.parseObject(Files.readString(file));
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.upgrade.client.updater_client.2"), e);
        }
        return new JSONObject();
    }

    private String resolveHealthFilePath() {
        String configured = readUpgradeConfig(UpgradeConfigKeys.KEY_UPDATER_HEALTH_FILE);
        return StrUtil.isBlank(configured) ? UpgradeConfigKeys.DEFAULT_UPDATER_HEALTH_FILE : configured;
    }

    private String resolveTaskFilePath() {
        String configured = readUpgradeConfig(UpgradeConfigKeys.KEY_UPDATER_TASK_FILE);
        return StrUtil.isBlank(configured) ? UpgradeConfigKeys.DEFAULT_UPDATER_TASK_FILE : configured;
    }

    public synchronized void submitTask(JSONObject task) {
        String taskFilePath = resolveTaskFilePath();
        Path temporary = null;
        try {
            UpdaterStatusVo currentStatus = detect();
            UpdaterLastTaskVo runningTask = currentStatus.getLastTask();
            if (Objects.nonNull(runningTask) && Objects.equals("RUNNING", runningTask.getState())) {
                log.error(Messages.get(
                        "log.application_core.upgrade.client.updater_client.3",
                        runningTask.getTaskId(),
                        runningTask.getAction()));
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.1"));
            }
            Path target = Path.of(taskFilePath).toAbsolutePath().normalize();
            Path parent = target.getParent();
            if (Objects.isNull(parent)) {
                log.error(Messages.get("log.application_core.upgrade.client.updater_client.4", target));
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.2"));
            }
            Files.createDirectories(parent);
            Path runningMarker = target.resolveSibling(target.getFileName() + ".running");
            if (Files.exists(target) || Files.exists(runningMarker)) {
                log.error(Messages.get("log.application_core.upgrade.client.updater_client.5", target));
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.1"));
            }
            temporary = Files.createTempFile(parent, "upgrade-task-", ".tmp");
            Files.writeString(temporary, task.toJSONString(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target);
            }
            temporary = null;
        } catch (FileAlreadyExistsException e) {
            log.error(Messages.get("log.application_core.upgrade.client.updater_client.5", taskFilePath));
            throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.1"));
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.client.updater_client.6", taskFilePath), e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.30"));
        } finally {
            if (Objects.nonNull(temporary)) {
                FileUtil.del(temporary.toFile());
            }
        }
    }

    public synchronized void cancelVersionTask() {
        Path temporary = null;
        try {
            UpdaterStatusVo currentStatus = detect();
            UpdaterLastTaskVo runningTask = currentStatus.getLastTask();
            boolean versionTask = Objects.nonNull(runningTask)
                    && (Objects.equals("UPGRADE", runningTask.getAction())
                            || Objects.equals("ROLLBACK", runningTask.getAction()));
            if (!versionTask || !Objects.equals("RUNNING", runningTask.getState())) {
                log.error(Messages.get("log.application_core.upgrade.client.updater_client.7"));
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.3"));
            }
            if (!runningTask.isCancellable()) {
                log.error(Messages.get(
                        "log.application_core.upgrade.client.updater_client.8",
                        runningTask.getTaskId(),
                        runningTask.getPhase()));
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.4"));
            }
            Path taskFile = Path.of(resolveTaskFilePath()).toAbsolutePath().normalize();
            Path parent = taskFile.getParent();
            if (Objects.isNull(parent) || StrUtil.isBlank(runningTask.getTaskId())) {
                log.error(Messages.get("log.application_core.upgrade.client.updater_client.9", taskFile));
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.5"));
            }
            Files.createDirectories(parent);
            Path target = taskFile.resolveSibling(taskFile.getFileName() + ".cancel");
            JSONObject request = new JSONObject();
            request.put("taskId", runningTask.getTaskId());
            request.put("requestedAt", Instant.now().toString());
            temporary = Files.createTempFile(parent, "upgrade-cancel-", ".tmp");
            setOwnerOnlyPermissions(temporary, false);
            Files.writeString(temporary, request.toJSONString(), StandardCharsets.UTF_8);
            try {
                Files.move(temporary, target, StandardCopyOption.ATOMIC_MOVE, StandardCopyOption.REPLACE_EXISTING);
            } catch (AtomicMoveNotSupportedException e) {
                Files.move(temporary, target, StandardCopyOption.REPLACE_EXISTING);
            }
            temporary = null;
            log.info(Messages.get(
                    "log.application_core.upgrade.client.updater_client.10",
                    runningTask.getTaskId(),
                    runningTask.getPhase()));
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.client.updater_client.11"), e);
            throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.5"));
        } finally {
            deleteQuietly(temporary);
        }
    }

    public synchronized void submitCertificateTask(
            JSONObject task, MultipartFile certificate, MultipartFile privateKey) {
        Path certificateFile = null;
        Path privateKeyFile = null;
        byte[] privateKeyBytes = null;
        try {
            byte[] certificateBytes = readPemUpload(certificate, false);
            privateKeyBytes = readPemUpload(privateKey, true);
            prepareCertificateStagingRoot();
            cleanupExpiredCertificateStaging();
            Path stagingRoot = resolveCertificateStagingRoot();
            certificateFile = stageSensitiveFile(stagingRoot, certificateBytes, "certificate-");
            privateKeyFile = stageSensitiveFile(stagingRoot, privateKeyBytes, "private-key-");
            task.put("certificateFile", certificateFile.toString());
            task.put("privateKeyFile", privateKeyFile.toString());
            submitTask(task);
            certificateFile = null;
            privateKeyFile = null;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.client.updater_client.12"), e);
            throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.6"));
        } finally {
            deleteQuietly(certificateFile);
            deleteQuietly(privateKeyFile);
            if (Objects.nonNull(privateKeyBytes)) {
                Arrays.fill(privateKeyBytes, (byte) 0);
            }
        }
    }

    private byte[] readPemUpload(MultipartFile file, boolean privateKey) throws Exception {
        if (Objects.isNull(file)
                || file.isEmpty()
                || file.getSize() <= 0
                || file.getSize() > MAX_CERTIFICATE_FILE_BYTES) {
            throw new ServiceException(
                    privateKey
                            ? Messages.get("error.application_core.upgrade.client.updater_client.18")
                            : Messages.get("error.application_core.upgrade.client.updater_client.19"));
        }
        String filename = StrUtil.blankToDefault(file.getOriginalFilename(), "").toLowerCase();
        if (!filename.endsWith(".pem")) {
            throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.7"));
        }
        byte[] content = file.getBytes();
        boolean markerFound = privateKey
                ? containsAscii(content, "-----BEGIN PRIVATE KEY-----")
                        || containsAscii(content, "-----BEGIN RSA PRIVATE KEY-----")
                        || containsAscii(content, "-----BEGIN EC PRIVATE KEY-----")
                : containsAscii(content, "-----BEGIN CERTIFICATE-----");
        if (!markerFound) {
            throw new ServiceException(
                    privateKey
                            ? Messages.get("error.application_core.upgrade.client.updater_client.20")
                            : Messages.get("error.application_core.upgrade.client.updater_client.21"));
        }
        return content;
    }

    private boolean containsAscii(byte[] content, String marker) {
        byte[] expected = marker.getBytes(StandardCharsets.US_ASCII);
        for (int offset = 0; offset <= content.length - expected.length; offset++) {
            boolean matched = true;
            for (int index = 0; index < expected.length; index++) {
                if (content[offset + index] != expected[index]) {
                    matched = false;
                    break;
                }
            }
            if (matched) {
                return true;
            }
        }
        return false;
    }

    private Path resolveCertificateStagingRoot() {
        Path taskFile = Path.of(resolveTaskFilePath()).toAbsolutePath().normalize();
        Path parent = taskFile.getParent();
        if (Objects.isNull(parent)) {
            throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.2"));
        }
        return parent.resolve("cert-staging").normalize();
    }

    private void prepareCertificateStagingRoot() throws Exception {
        Path stagingRoot = resolveCertificateStagingRoot();
        rejectSymlinkComponents(stagingRoot);
        Files.createDirectories(stagingRoot);
        rejectSymlinkComponents(stagingRoot);
        setOwnerOnlyPermissions(stagingRoot, true);
    }

    private Path stageSensitiveFile(Path stagingRoot, byte[] content, String prefix) throws Exception {
        Path temporary = Files.createTempFile(stagingRoot, prefix, ".tmp");
        try {
            setOwnerOnlyPermissions(temporary, false);
            Files.write(temporary, content);
            setOwnerOnlyPermissions(temporary, false);
            return temporary.toAbsolutePath().normalize();
        } catch (Exception e) {
            deleteQuietly(temporary);
            throw e;
        }
    }

    private void cleanupExpiredCertificateStaging() {
        Path stagingRoot = resolveCertificateStagingRoot();
        Instant threshold = Instant.now().minusSeconds(CERTIFICATE_STAGING_TTL_SECONDS);
        try (var paths = Files.list(stagingRoot)) {
            paths.filter(path -> !Files.isSymbolicLink(path) && Files.isRegularFile(path))
                    .filter(path -> {
                        try {
                            return Files.getLastModifiedTime(path).toInstant().isBefore(threshold);
                        } catch (Exception e) {
                            return false;
                        }
                    })
                    .forEach(this::deleteQuietly);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.upgrade.client.updater_client.13"));
        }
    }

    private void rejectSymlinkComponents(Path requested) throws Exception {
        Path current = requested.toAbsolutePath().normalize();
        while (Objects.nonNull(current)) {
            if (Files.isSymbolicLink(current)) {
                throw new ServiceException(Messages.get("error.application_core.upgrade.client.updater_client.8"));
            }
            current = current.getParent();
        }
    }

    private void setOwnerOnlyPermissions(Path path, boolean directory) throws Exception {
        try {
            Set<PosixFilePermission> permissions = directory
                    ? EnumSet.of(
                            PosixFilePermission.OWNER_READ,
                            PosixFilePermission.OWNER_WRITE,
                            PosixFilePermission.OWNER_EXECUTE)
                    : EnumSet.of(PosixFilePermission.OWNER_READ, PosixFilePermission.OWNER_WRITE);
            Files.setPosixFilePermissions(path, permissions);
        } catch (UnsupportedOperationException ignored) {
        }
    }

    private void deleteQuietly(Path path) {
        if (Objects.isNull(path)) {
            return;
        }
        try {
            Files.deleteIfExists(path);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.upgrade.client.updater_client.14"));
        }
    }

    public UpdaterLogVo readRecentLogs() {
        UpdaterLogVo vo = new UpdaterLogVo();
        vo.setLines(List.of());
        Path logFile =
                Path.of(resolveHealthFilePath()).toAbsolutePath().normalize().resolveSibling(UPDATER_LOG_FILE_NAME);
        vo.setLogFile(logFile.toString());
        if (!Files.isRegularFile(logFile)) {
            vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.16"));
            return vo;
        }
        try {
            vo.setLines(readTailLines(logFile));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.client.updater_client.15", logFile), e);
            vo.setMessage(Messages.get("error.application_core.upgrade.client.updater_client.17"));
        }
        return vo;
    }

    private List<String> readTailLines(Path file) throws Exception {
        long size = Files.size(file);
        int readBytes = (int) Math.min(size, MAX_LOG_TAIL_BYTES);
        byte[] buffer = new byte[readBytes];
        try (RandomAccessFile raf = new RandomAccessFile(file.toFile(), "r")) {
            raf.seek(size - readBytes);
            raf.readFully(buffer);
        }
        String[] parts = new String(buffer, StandardCharsets.UTF_8).split("\r?\n");
        int start = (size > readBytes && parts.length > 1) ? 1 : 0;
        List<String> lines = new ArrayList<>();
        for (int i = start; i < parts.length; i++) {
            if (StrUtil.isNotBlank(parts[i])) {
                lines.add(parts[i]);
            }
        }
        if (lines.size() > MAX_LOG_LINES) {
            return new ArrayList<>(lines.subList(lines.size() - MAX_LOG_LINES, lines.size()));
        }
        return lines;
    }

    private boolean isHeartbeatStale(JSONObject health, File healthFile) {
        Long heartbeatAt = health.getLong("updatedAtEpochMs");
        if (Objects.nonNull(heartbeatAt) && heartbeatAt > 0L) {
            return System.currentTimeMillis() - heartbeatAt > HEARTBEAT_STALE_MS;
        }
        long fileModifiedAt = healthFile.lastModified();
        return fileModifiedAt > 0L && System.currentTimeMillis() - fileModifiedAt > HEARTBEAT_STALE_MS;
    }

    private UpdaterLastTaskVo parseLastTask(JSONObject health) {
        JSONObject lastTask = health.getJSONObject("lastTask");
        if (Objects.isNull(lastTask)) {
            return null;
        }
        UpdaterLastTaskVo vo = new UpdaterLastTaskVo();
        vo.setTaskId(lastTask.getString("taskId"));
        vo.setAction(lastTask.getString("action"));
        vo.setState(lastTask.getString("state"));
        vo.setMessage(lastTask.getString("message"));
        Integer progress = lastTask.getInteger("progress");
        vo.setProgress(Objects.isNull(progress) ? 0 : Math.max(0, Math.min(100, progress)));
        vo.setPhase(lastTask.getString("phase"));
        vo.setStartedAt(lastTask.getString("startedAt"));
        vo.setUpdatedAt(lastTask.getString("updatedAt"));
        vo.setFinishedAt(lastTask.getString("finishedAt"));
        vo.setCancellable(Boolean.TRUE.equals(lastTask.getBoolean("cancellable")));
        vo.setCancelRequested(Boolean.TRUE.equals(lastTask.getBoolean("cancelRequested")));
        JSONObject checks = lastTask.getJSONObject("checks");
        if (Objects.nonNull(checks)) {
            Map<String, DeploymentCheckVo> parsed = new HashMap<>();
            checks.forEach(
                    (key, value) -> parsed.put(key, JSONObject.from(value).to(DeploymentCheckVo.class)));
            vo.setChecks(parsed);
        }
        return vo;
    }

    private String readUpgradeConfig(String key) {
        try {
            Map<String, String> configMap = configService.getConfigValues(UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE);
            return StrUtil.trimToNull(configMap.get(key));
        } catch (Exception e) {
            return null;
        }
    }
}
