package cn.tolim.righthand.application.core.media.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.util.MediaTaskPayloadSanitizer;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.communal.config.RightHandAppConfig;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.PreDestroy;
import java.io.BufferedWriter;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.nio.file.Files;
import java.nio.file.Path;
import java.nio.file.Paths;
import java.nio.file.StandardOpenOption;
import java.time.LocalDate;
import java.time.LocalDateTime;
import java.time.format.DateTimeFormatter;
import java.util.Objects;
import java.util.UUID;
import java.util.concurrent.ArrayBlockingQueue;
import java.util.concurrent.ThreadPoolExecutor;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicLong;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
public class MediaTaskArchiveService {

    private static final String CONFIG_CATEGORY = "media";
    private static final String CONFIG_ARCHIVE_ENABLED = "media_task_archive_enabled";
    private static final long CONFIG_CACHE_TTL_MILLIS = 10_000L;
    private static final long HARD_MAX_FILE_BYTES = 100L * 1024L * 1024L;
    private static final int ARCHIVE_QUEUE_CAPACITY = 1000;
    private static final long SHUTDOWN_WAIT_SECONDS = 5L;
    private static final DateTimeFormatter ARCHIVE_TIME_FORMAT = DateTimeFormatter.ofPattern("yyyy-MM-dd HH:mm:ss");
    private static final DateTimeFormatter FILE_DATE_FORMAT = DateTimeFormatter.ofPattern("yyyyMMdd");

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final IRightHandConfigService rightHandConfigService;
    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    @Value("${right-hand.media-task-archive.sub-path:media-task-archive/request-response}")
    private String archiveSubPath;

    @Value("${right-hand.media-task-archive.max-file-size-mb:100}")
    private long configuredMaxFileSizeMb;

    private volatile boolean cachedArchiveEnabled = false;
    private volatile long archiveConfigExpireAt = 0L;
    private final Object configRefreshMonitor = new Object();

    private final AtomicLong droppedArchiveCount = new AtomicLong(0L);
    private final ThreadPoolExecutor archiveExecutor = new ThreadPoolExecutor(
            1,
            1,
            0L,
            TimeUnit.MILLISECONDS,
            new ArrayBlockingQueue<>(ARCHIVE_QUEUE_CAPACITY),
            runnable -> {
                Thread thread = new Thread(runnable, "media-task-archive-writer");
                thread.setDaemon(true);
                return thread;
            },
            (runnable, executor) -> {
                long dropped = droppedArchiveCount.incrementAndGet();
                log.warn(Messages.get("log.application_core.media.service.media_task_archive_service.1", dropped));
            });

    private final Object writerMonitor = new Object();
    private final String writerInstanceId = UUID.randomUUID().toString().substring(0, 8);
    private BufferedWriter currentWriter;
    private LocalDate currentFileDate;
    private long currentFileBytes;
    private int currentPartIndex;

    public MediaTaskArchiveService(
            IRightHandConfigService rightHandConfigService, RightHandMediaTaskMapper rightHandMediaTaskMapper) {
        this.rightHandConfigService = rightHandConfigService;
        this.rightHandMediaTaskMapper = rightHandMediaTaskMapper;
    }

    public PreparedTerminalPayload prepareTerminalPayload(
            RightHandMediaTask task, String targetStatus, String rawResponseJson) {
        String safeRequestJson =
                MediaTaskPayloadSanitizer.sanitizeForStorage(Objects.isNull(task) ? null : task.getRequestJson());
        String safeResponseJson = MediaTaskPayloadSanitizer.sanitizeForStorage(rawResponseJson);
        if (task != null && "TEXT".equals(task.getMediaType())) {
            safeRequestJson = cn.tolim.righthand.application.core.media.provider.ReasoningContentSanitizer.sanitizeJson(
                    safeRequestJson);
            safeResponseJson =
                    cn.tolim.righthand.application.core.media.provider.ReasoningContentSanitizer.sanitizeJson(
                            safeResponseJson);
        }
        if (Objects.isNull(task) || !isTerminal(targetStatus)) {
            return new PreparedTerminalPayload(safeRequestJson, safeResponseJson, null);
        }

        boolean firstTerminalCompaction = !MediaTaskPayloadSanitizer.isPayloadCompacted(safeRequestJson);
        boolean h3Source = cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants.PROTOCOL_VIDEO.equals(
                        task.getProtocol())
                && cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants.REAL_MODEL_CODE.equals(
                        task.getModelName());
        String compactRequestJson =
                MediaTaskPayloadSanitizer.sanitizeForStorage(MediaTaskPayloadSanitizer.compactTerminalRequest(
                        task.getMediaType(), targetStatus, safeRequestJson, h3Source));

        ArchiveRecord archiveRecord = null;
        if (firstTerminalCompaction
                && (StrUtil.isNotBlank(safeRequestJson) || StrUtil.isNotBlank(safeResponseJson))
                && isArchiveEnabled()) {
            archiveRecord = ArchiveRecord.from(task, targetStatus, safeRequestJson, safeResponseJson);
        }
        String compactResponse = "TEXT".equals(task.getMediaType()) && "SUCCEEDED".equals(targetStatus)
                ? cn.tolim.righthand.application.core.media.provider.TextToolResultSupport.compactSnapshot(
                        safeResponseJson)
                : "";
        if ("TEXT".equals(task.getMediaType())
                && "SUCCEEDED".equals(targetStatus)
                && cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3ContextIrClient.PROTOCOL.equals(
                        task.getProtocol())) {
            compactResponse =
                    cn.tolim.righthand.application.core.media.provider.impl.MinimaxH3ContextIrClient
                            .compactResultMetadata(safeResponseJson);
        }
        return new PreparedTerminalPayload(compactRequestJson, compactResponse, archiveRecord);
    }

    public void archiveAfterCommit(PreparedTerminalPayload preparedPayload) {
        if (Objects.isNull(preparedPayload) || Objects.isNull(preparedPayload.archiveRecord)) {
            return;
        }
        Runnable enqueue = () -> archiveExecutor.execute(() -> writeArchiveRecord(preparedPayload.archiveRecord));
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    enqueue.run();
                }
            });
            return;
        }
        enqueue.run();
    }

    public void removeConsumedFanInContext(Long taskId, String contextKey) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(contextKey)) {
            return;
        }
        try {
            RightHandMediaTask task = rightHandMediaTaskMapper
                    .selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                            .select(
                                    RightHandMediaTask::getId,
                                    RightHandMediaTask::getUserId,
                                    RightHandMediaTask::getStatus,
                                    RightHandMediaTask::getRequestJson)
                            .eq(RightHandMediaTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.isNull(task) || !isTerminal(task.getStatus())) {
                return;
            }
            String compactRequest =
                    MediaTaskPayloadSanitizer.removeConsumedFanInContext(task.getRequestJson(), contextKey);
            if (Objects.equals(compactRequest, task.getRequestJson())) {
                return;
            }
            String operator = Objects.isNull(task.getUserId()) ? "" : String.valueOf(task.getUserId());
            rightHandMediaTaskMapper.update(
                    null,
                    Wrappers.<RightHandMediaTask>lambdaUpdate()
                            .eq(RightHandMediaTask::getId, taskId)
                            .in(
                                    RightHandMediaTask::getStatus,
                                    MediaTaskStatus.SUCCEEDED.name(),
                                    MediaTaskStatus.FAILED.name())
                            .set(RightHandMediaTask::getRequestJson, compactRequest)
                            .set(RightHandMediaTask::getUpdateBy, operator)
                            .set(RightHandMediaTask::getUpdateTime, new java.util.Date()));
        } catch (Exception exception) {
            log.warn(
                    Messages.get("log.application_core.media.service.media_task_archive_service.2", taskId, contextKey),
                    exception);
        }
    }

    private boolean isArchiveEnabled() {
        long now = System.currentTimeMillis();
        if (now < archiveConfigExpireAt) {
            return cachedArchiveEnabled;
        }
        synchronized (configRefreshMonitor) {
            now = System.currentTimeMillis();
            if (now < archiveConfigExpireAt) {
                return cachedArchiveEnabled;
            }
            boolean enabled = false;
            try {
                RightHandConfig config = rightHandConfigService
                        .list(Wrappers.<RightHandConfig>lambdaQuery()
                                .select(RightHandConfig::getConfigValue)
                                .eq(RightHandConfig::getCategory, CONFIG_CATEGORY)
                                .eq(RightHandConfig::getConfigName, CONFIG_ARCHIVE_ENABLED)
                                .eq(RightHandConfig::getDelFlag, "0")
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                enabled = Objects.nonNull(config) && parseEnabled(config.getConfigValue());
            } catch (Exception exception) {
                log.warn(Messages.get(
                        "log.application_core.media.service.media_task_archive_service.3", exception.getMessage()));
            }
            cachedArchiveEnabled = enabled;
            archiveConfigExpireAt = now + CONFIG_CACHE_TTL_MILLIS;
            return enabled;
        }
    }

    private boolean parseEnabled(String value) {
        if (StrUtil.isBlank(value)) {
            return false;
        }
        String normalized = value.trim();
        return "true".equalsIgnoreCase(normalized)
                || "1".equals(normalized)
                || "yes".equalsIgnoreCase(normalized)
                || "on".equalsIgnoreCase(normalized);
    }

    private boolean isTerminal(String status) {
        return Objects.equals(status, MediaTaskStatus.SUCCEEDED.name())
                || Objects.equals(status, MediaTaskStatus.FAILED.name())
                || Objects.equals(status, MediaTaskStatus.CANCELLED.name());
    }

    private void writeArchiveRecord(ArchiveRecord archiveRecord) {
        try {
            String line = toArchiveLine(archiveRecord);
            byte[] lineBytes = (line + "\n").getBytes(StandardCharsets.UTF_8);
            long maxFileBytes = effectiveMaxFileBytes();
            if (lineBytes.length > maxFileBytes) {
                log.warn(Messages.get(
                        "log.application_core.media.service.media_task_archive_service.4",
                        archiveRecord.taskId,
                        lineBytes.length));
                return;
            }
            synchronized (writerMonitor) {
                ensureWriter(lineBytes.length, maxFileBytes);
                currentWriter.write(line);
                currentWriter.write('\n');
                currentWriter.flush();
                currentFileBytes += lineBytes.length;
            }
        } catch (Exception exception) {
            synchronized (writerMonitor) {
                closeCurrentWriter();
            }
            log.warn(Messages.get(
                    "log.application_core.media.service.media_task_archive_service.5",
                    archiveRecord.taskId,
                    exception.getMessage()));
        }
    }

    private String toArchiveLine(ArchiveRecord record) throws IOException {
        ObjectNode root = OBJECT_MAPPER.createObjectNode();
        root.put("taskId", record.taskId);
        putNullable(root, "userId", record.userId);
        putNullable(root, "projectId", record.projectId);
        putNullable(root, "episodeId", record.episodeId);
        putNullable(root, "mediaType", record.mediaType);
        putNullable(root, "status", record.status);
        putNullable(root, "modelName", record.modelName);
        putNullable(root, "providerTaskId", record.providerTaskId);
        putNullable(root, "requestHash", record.requestHash);
        putNullable(root, "bizTaskId", record.bizTaskId);
        putNullable(root, "bizTaskType", record.bizTaskType);
        root.put("archivedAt", ARCHIVE_TIME_FORMAT.format(record.archivedAt));
        root.set("requestJson", parsePayload(record.requestJson));
        root.set("responseJson", parsePayload(record.responseJson));
        return OBJECT_MAPPER.writeValueAsString(root);
    }

    private JsonNode parsePayload(String payload) {
        if (StrUtil.isBlank(payload)) {
            return OBJECT_MAPPER.nullNode();
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(payload);
            return Objects.isNull(node) ? OBJECT_MAPPER.nullNode() : node;
        } catch (Exception exception) {
            return OBJECT_MAPPER.getNodeFactory().textNode(payload);
        }
    }

    private void putNullable(ObjectNode root, String fieldName, Object value) {
        if (value instanceof Long longValue) {
            root.put(fieldName, longValue);
        } else if (Objects.nonNull(value)) {
            root.put(fieldName, String.valueOf(value));
        } else {
            root.putNull(fieldName);
        }
    }

    private void ensureWriter(long nextLineBytes, long maxFileBytes) throws IOException {
        LocalDate today = LocalDate.now();
        boolean rotate = Objects.isNull(currentWriter)
                || !Objects.equals(today, currentFileDate)
                || currentFileBytes + nextLineBytes > maxFileBytes;
        if (!rotate) {
            return;
        }
        closeCurrentWriter();
        Path archiveDirectory = resolveArchiveDirectory();
        Files.createDirectories(archiveDirectory);
        currentFileDate = today;
        currentFileBytes = 0L;
        currentPartIndex++;
        String fileName = "media-task-"
                + FILE_DATE_FORMAT.format(today)
                + "-" + writerInstanceId
                + "-" + String.format("%04d", currentPartIndex)
                + ".jsonl";
        Path file = archiveDirectory.resolve(fileName).normalize();
        if (!file.startsWith(archiveDirectory)) {
            throw new IOException(Messages.get("error.application_core.media.service.media_task_archive_service.1"));
        }
        currentWriter = Files.newBufferedWriter(
                file, StandardCharsets.UTF_8, StandardOpenOption.CREATE_NEW, StandardOpenOption.WRITE);
        log.info(Messages.get("log.application_core.media.service.media_task_archive_service.6", file));
    }

    private Path resolveArchiveDirectory() throws IOException {
        if (StrUtil.isBlank(RightHandAppConfig.getProfile())) {
            throw new IOException(Messages.get("error.application_core.media.service.media_task_archive_service.2"));
        }
        Path profile =
                Paths.get(RightHandAppConfig.getProfile()).toAbsolutePath().normalize();
        Path profileName = profile.getFileName();
        if (Objects.isNull(profileName)) {
            throw new IOException(Messages.get("error.application_core.media.service.media_task_archive_service.3"));
        }
        Path privateRoot =
                Path.of(RightHandAppConfig.getPrivateProfile()).toAbsolutePath().normalize();
        Path archiveDirectory = privateRoot.resolve(archiveSubPath).normalize();
        if (!archiveDirectory.startsWith(privateRoot)) {
            throw new IOException(Messages.get("error.application_core.media.service.media_task_archive_service.4"));
        }
        return archiveDirectory;
    }

    private long effectiveMaxFileBytes() {
        long configuredBytes;
        try {
            configuredBytes = Math.multiplyExact(configuredMaxFileSizeMb, 1024L * 1024L);
        } catch (ArithmeticException exception) {
            configuredBytes = HARD_MAX_FILE_BYTES;
        }
        if (configuredBytes <= 0L) {
            return HARD_MAX_FILE_BYTES;
        }
        return Math.min(configuredBytes, HARD_MAX_FILE_BYTES);
    }

    @PreDestroy
    public void shutdownArchiveWriter() {
        archiveExecutor.shutdown();
        try {
            if (!archiveExecutor.awaitTermination(SHUTDOWN_WAIT_SECONDS, TimeUnit.SECONDS)) {
                archiveExecutor.shutdownNow();
            }
        } catch (InterruptedException exception) {
            Thread.currentThread().interrupt();
            archiveExecutor.shutdownNow();
        }
        synchronized (writerMonitor) {
            closeCurrentWriter();
        }
    }

    private void closeCurrentWriter() {
        if (Objects.isNull(currentWriter)) {
            return;
        }
        try {
            currentWriter.flush();
            currentWriter.close();
        } catch (IOException exception) {
            log.warn(Messages.get(
                    "log.application_core.media.service.media_task_archive_service.7", exception.getMessage()));
        } finally {
            currentWriter = null;
            currentFileBytes = 0L;
        }
    }

    public static final class PreparedTerminalPayload {
        private final String requestJson;
        private final String responseJson;
        private final ArchiveRecord archiveRecord;

        private PreparedTerminalPayload(String requestJson, String responseJson, ArchiveRecord archiveRecord) {
            this.requestJson = requestJson;
            this.responseJson = responseJson;
            this.archiveRecord = archiveRecord;
        }

        public String getRequestJson() {
            return requestJson;
        }

        public String getResponseJson() {
            return responseJson;
        }
    }

    private static final class ArchiveRecord {
        private final Long taskId;
        private final Long userId;
        private final Long projectId;
        private final Long episodeId;
        private final String mediaType;
        private final String status;
        private final String modelName;
        private final String providerTaskId;
        private final String requestHash;
        private final Long bizTaskId;
        private final String bizTaskType;
        private final String requestJson;
        private final String responseJson;
        private final LocalDateTime archivedAt;

        private ArchiveRecord(RightHandMediaTask task, String status, String requestJson, String responseJson) {
            this.taskId = task.getId();
            this.userId = task.getUserId();
            this.projectId = task.getProjectId();
            this.episodeId = task.getEpisodeId();
            this.mediaType = task.getMediaType();
            this.status = status;
            this.modelName = task.getModelName();
            this.providerTaskId = task.getProviderTaskId();
            this.requestHash = task.getRequestHash();
            this.bizTaskId = task.getBizTaskId();
            this.bizTaskType = task.getBizTaskType();
            this.requestJson = requestJson;
            this.responseJson = responseJson;
            this.archivedAt = LocalDateTime.now();
        }

        private static ArchiveRecord from(
                RightHandMediaTask task, String status, String requestJson, String responseJson) {
            return new ArchiveRecord(task, status, requestJson, responseJson);
        }
    }
}
