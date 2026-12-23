package cn.tolim.righthand.application.core.upgrade.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.upgrade.client.UpdaterClient;
import cn.tolim.righthand.application.core.upgrade.constant.UpgradeConfigKeys;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigTestDto;
import cn.tolim.righthand.application.core.upgrade.dto.DeploymentConfigVo;
import cn.tolim.righthand.application.core.upgrade.dto.DocLinksVo;
import cn.tolim.righthand.application.core.upgrade.dto.HttpsCertificateUploadDto;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialApiStatusVo;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialGatewaySaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.OfficialGatewaySettingVo;
import cn.tolim.righthand.application.core.upgrade.dto.RollbackRequestDto;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterLogVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpdaterStatusVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeHostResourceVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeManifest;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSaveDto;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeSourceSettingVo;
import cn.tolim.righthand.application.core.upgrade.dto.UpgradeStatusVo;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfig;
import cn.tolim.righthand.application.core.upgrade.gateway.OfficialGatewayConfigProvider;
import cn.tolim.righthand.application.core.upgrade.service.ISystemUpgradeService;
import cn.tolim.righthand.application.core.upgrade.util.ManifestSignatureVerifier;
import cn.tolim.righthand.application.core.upgrade.util.RightHandManifestPolicy;
import cn.tolim.righthand.application.core.upgrade.util.VersionCompareUtil;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.io.IOException;
import java.lang.management.ManagementFactory;
import java.net.URI;
import java.nio.file.Files;
import java.nio.file.Path;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.atomic.AtomicReference;
import java.util.regex.Pattern;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class SystemUpgradeServiceImpl implements ISystemUpgradeService {

    private static final long MANIFEST_CACHE_TTL_MS = 24 * 60 * 60_000L;

    private static final long MANIFEST_ERROR_TTL_MS = 5 * 60_000L;

    private static final int FETCH_TIMEOUT_MS = 5_000;

    private static final int ONLINE_UPGRADE_WARNING_CPU_CORES = 4;

    private static final long ONLINE_UPGRADE_WARNING_MEMORY_BYTES = 4L * 1024 * 1024 * 1024;

    private static final int MAX_MANIFEST_BYTES = 256 * 1024;

    private final IRightHandConfigService rightHandConfigService;
    private final ConfigService configService;
    private final UpdaterClient updaterClient;
    private final OfficialGatewayConfigProvider officialGatewayConfigProvider;
    private final RedisCache redisCache;

    @Value("${right-hand.upgrade.current-version:1.0.0}")
    private String packagedProductVersion;

    private static final List<String> RELEASE_COMPONENTS =
            List.of("server", "admin", "web", "sql", "updater", "deployment");

    private static final Path INSTALLED_BUILD_INFO = Path.of("build-info.json");
    private static final Pattern PRODUCT_VERSION =
            Pattern.compile("[0-9]+\\.[0-9]+\\.[0-9]+(?:-[0-9A-Za-z]+(?:[.-][0-9A-Za-z]+)*)?");

    private String installedProductVersion() {
        if (!Files.isRegularFile(INSTALLED_BUILD_INFO)) {
            return packagedProductVersion;
        }
        try {
            String version =
                    JSON.parseObject(Files.readString(INSTALLED_BUILD_INFO)).getString("version");
            if (version != null && PRODUCT_VERSION.matcher(version).matches()) {
                return version;
            }
        } catch (IOException | RuntimeException ex) {
            log.debug(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.1"), ex);
        }
        return packagedProductVersion;
    }

    @Value("${right-hand.upgrade.manifest-public-key:}")
    private String manifestPublicKey;

    @FunctionalInterface
    interface ManifestBodyFetcher {
        String fetch(String manifestUrl) throws Exception;
    }

    private static final class ManifestHttpStatusException extends Exception {

        private final int statusCode;

        private ManifestHttpStatusException(int statusCode) {
            super("HTTP " + statusCode);
            this.statusCode = statusCode;
        }

        private int statusCode() {
            return statusCode;
        }
    }

    private ManifestBodyFetcher manifestBodyFetcher = this::fetchManifestBody;

    void setManifestBodyFetcher(ManifestBodyFetcher manifestBodyFetcher) {
        this.manifestBodyFetcher = manifestBodyFetcher;
    }

    private final AtomicReference<ManifestSnapshot> manifestCache = new AtomicReference<>();

    @Override
    public UpgradeStatusVo getStatus(boolean forceRefresh) {
        String currentVersion = installedProductVersion();
        ManifestSnapshot snapshot = loadManifestSnapshot(forceRefresh);
        Map<String, String> upgradeConfig = readUpgradeConfig();

        UpgradeStatusVo vo = new UpgradeStatusVo();
        vo.setCurrentVersion(currentVersion);
        vo.setCheckedAt(snapshot.checkedAt);
        vo.setCheckError(snapshot.error);
        vo.setManifestUrl(Objects.nonNull(snapshot.sourceUrl) ? snapshot.sourceUrl : resolveManifestUrl());

        String updaterDownloadUrl = resolveUpdaterDownloadUrl(upgradeConfig);
        UpgradeManifest manifest =
                RightHandManifestPolicy.isRightHandManifest(snapshot.manifest) ? snapshot.manifest : null;
        if (manifest != null) {
            vo.setLatestVersion(manifest.getProductVersion());
            vo.setLatestChannel(StrUtil.blankToDefault(manifest.getChannel(), UpgradeConfigKeys.CHANNEL_STABLE));
            vo.setHasUpdate(VersionCompareUtil.isNewer(manifest.getProductVersion(), currentVersion));
            String minimumVersion = StrUtil.trimToNull(manifest.getMinimumVersion());
            vo.setMinimumVersion(minimumVersion);
            vo.setBelowMinimumVersion(
                    StrUtil.isNotBlank(minimumVersion) && VersionCompareUtil.isNewer(minimumVersion, currentVersion));
            if (vo.isHasUpdate()) {
                vo.setUpdateComponents(resolveUpdateComponents(manifest, currentVersion));
            }
            vo.setReleaseNotes(manifest.getReleaseNotes());
            vo.setPublishedAt(manifest.getPublishedAt());
            vo.setRollbackReleases(manifest.getRollbackReleases());
            vo.setDocsUrl(StrUtil.trimToNull(manifest.getDocsUrl()));
            vo.setPromptDocsUrl(StrUtil.trimToNull(manifest.getPromptDocsUrl()));
            if (manifest.getReleasePages() != null) {
                vo.setGiteeReleaseUrl(manifest.getReleasePages().getGitee());
                vo.setGithubReleaseUrl(manifest.getReleasePages().getGithub());
            }
            if (manifest.getUpdater() != null
                    && StrUtil.isNotBlank(manifest.getUpdater().getDownloadUrl())) {
                updaterDownloadUrl = manifest.getUpdater().getDownloadUrl().trim();
            }
        }
        vo.setUpdaterDownloadUrl(updaterDownloadUrl);
        vo.setUpdater(buildUpdaterStatus(manifest));
        vo.setHostResources(detectHostResources());
        vo.setOfficialApi(buildOfficialApiStatus(manifest));
        return vo;
    }

    private List<String> resolveUpdateComponents(UpgradeManifest manifest, String currentVersion) {
        UpgradeManifest.ComponentRelease release = manifest.getComponentRelease();
        if (release == null
                || release.getRevisions() == null
                || StrUtil.isBlank(release.getBaselineProductVersion())
                || currentVersion.contains("-")
                || VersionCompareUtil.isNewer(release.getBaselineProductVersion(), currentVersion)
                || !release.getRevisions().keySet().containsAll(RELEASE_COMPONENTS)) {
            return null;
        }
        return RELEASE_COMPONENTS.stream()
                .filter(name ->
                        VersionCompareUtil.isNewer(release.getRevisions().get(name), currentVersion))
                .toList();
    }

    private UpgradeHostResourceVo detectHostResources() {
        UpgradeHostResourceVo vo = new UpgradeHostResourceVo();
        vo.setWarningCpuCores(ONLINE_UPGRADE_WARNING_CPU_CORES);
        vo.setWarningMemoryBytes(ONLINE_UPGRADE_WARNING_MEMORY_BYTES);
        try {
            java.lang.management.OperatingSystemMXBean operatingSystem = ManagementFactory.getOperatingSystemMXBean();
            int cpuCores = operatingSystem.getAvailableProcessors();
            long totalMemoryBytes = 0L;
            if (operatingSystem instanceof com.sun.management.OperatingSystemMXBean extendedOperatingSystem) {
                totalMemoryBytes = extendedOperatingSystem.getTotalMemorySize();
            }
            vo.setCpuCores(cpuCores);
            vo.setTotalMemoryBytes(totalMemoryBytes);
            vo.setDetected(cpuCores > 0 && totalMemoryBytes > 0L);
            vo.setOnlineUpgradeRisk(isOnlineUpgradeResourceRisk(cpuCores, totalMemoryBytes));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.2"), e);
            vo.setDetected(false);
            vo.setOnlineUpgradeRisk(false);
        }
        return vo;
    }

    static boolean isOnlineUpgradeResourceRisk(int cpuCores, long totalMemoryBytes) {
        boolean cpuRisk = cpuCores > 0 && cpuCores <= ONLINE_UPGRADE_WARNING_CPU_CORES;
        boolean memoryRisk = totalMemoryBytes > 0L && totalMemoryBytes <= ONLINE_UPGRADE_WARNING_MEMORY_BYTES;
        return cpuRisk || memoryRisk;
    }

    @Override
    public DocLinksVo getDocLinks() {
        ManifestSnapshot snapshot = manifestCache.get();
        if (Objects.isNull(snapshot) || !RightHandManifestPolicy.isRightHandManifest(snapshot.manifest)) {
            return new DocLinksVo();
        }
        DocLinksVo cached = readDocLinksCache();
        if (Objects.nonNull(cached)) {
            return cached;
        }
        return cacheDocLinks(snapshot.manifest);
    }

    private DocLinksVo readDocLinksCache() {
        try {
            return redisCache.getCacheObject(CacheConstants.UPGRADE_DOC_LINKS_KEY);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.3"), e);
            return null;
        }
    }

    private DocLinksVo cacheDocLinks(UpgradeManifest manifest) {
        DocLinksVo links = new DocLinksVo();
        links.setDocsUrl(StrUtil.trimToNull(manifest.getDocsUrl()));
        links.setPromptDocsUrl(StrUtil.trimToNull(manifest.getPromptDocsUrl()));
        links.setRefreshedAt(DateUtils.getTime());
        try {
            redisCache.setCacheObject(CacheConstants.UPGRADE_DOC_LINKS_KEY, links);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.4"), e);
        }
        return links;
    }

    @Override
    public UpdaterLogVo getUpdaterLogs() {
        return updaterClient.readRecentLogs();
    }

    @Override
    public DeploymentConfigVo getDeploymentConfig() {
        UpdaterStatusVo updater = updaterClient.detect();
        if (Objects.isNull(updater.getDeploymentConfig())) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.5",
                    updater.getStatus(),
                    updater.getProtocolVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.1"));
        }
        return updater.getDeploymentConfig();
    }

    @Override
    public String validateDeploymentConfig(DeploymentConfigSaveDto saveDto) {
        return submitDeploymentConfigTask("CONFIG_VALIDATE", saveDto);
    }

    @Override
    public String applyDeploymentConfig(DeploymentConfigSaveDto saveDto) {
        return submitDeploymentConfigTask("CONFIG_APPLY", saveDto);
    }

    @Override
    public String rollbackDeploymentConfig() {
        String currentVersion = installedProductVersion();
        requireConfigCapableUpdater();
        JSONObject task = buildTask("CONFIG_ROLLBACK", currentVersion, currentVersion);
        updaterClient.submitTask(task);
        log.info(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.6"));
        return "配置恢复任务已受理";
    }

    @Override
    public String testDeploymentConfig(DeploymentConfigTestDto testDto) {
        String currentVersion = installedProductVersion();
        requireConfigCapableUpdater();
        if (Objects.isNull(testDto) || CollectionUtil.isEmpty(testDto.getTargets())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.7"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.2"));
        }
        Set<String> allowedTargets = Set.of("config", "dns", "certificate", "https", "mysql", "redis", "rocketmq");
        List<String> targets = testDto.getTargets().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .map(String::toLowerCase)
                .distinct()
                .collect(Collectors.toList());
        if (targets.isEmpty() || !allowedTargets.containsAll(targets)) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.8"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.3"));
        }
        JSONObject task = buildTask("CONFIG_TEST", currentVersion, currentVersion);
        if (Objects.nonNull(testDto.getConfigPath())) {
            task.put("configPath", testDto.getConfigPath().trim());
        }
        task.put("configValues", buildDeploymentConfigValues(testDto));
        task.put("testTargets", targets);
        updaterClient.submitTask(task);
        log.info(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.9", targets));
        return "配置诊断任务已受理";
    }

    @Override
    public String installHttpsCertificate(HttpsCertificateUploadDto uploadDto) {
        String currentVersion = installedProductVersion();
        requireConfigCapableUpdater();
        if (Objects.isNull(uploadDto)
                || Objects.isNull(uploadDto.getCertificate())
                || Objects.isNull(uploadDto.getPrivateKey())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.10"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.4"));
        }
        if (StrUtil.isBlank(uploadDto.getHttpsPublicDomain()) || StrUtil.isBlank(uploadDto.getHttpsAdminDomain())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.11"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.5"));
        }
        if (uploadDto
                .getHttpsPublicDomain()
                .trim()
                .equalsIgnoreCase(uploadDto.getHttpsAdminDomain().trim())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.12"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.6"));
        }
        JSONObject task = buildTask("CERT_INSTALL", currentVersion, currentVersion);
        if (StrUtil.isNotBlank(uploadDto.getConfigPath())) {
            task.put("configPath", uploadDto.getConfigPath().trim());
        }
        JSONObject values = new JSONObject();
        putDeploymentValue(values, "HTTPS_PUBLIC_DOMAIN", uploadDto.getHttpsPublicDomain(), false);
        putDeploymentValue(values, "HTTPS_ADMIN_DOMAIN", uploadDto.getHttpsAdminDomain(), false);
        task.put("configValues", values);
        updaterClient.submitCertificateTask(task, uploadDto.getCertificate(), uploadDto.getPrivateKey());
        log.info(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.13"));
        return "证书安装任务已受理";
    }

    private UpdaterStatusVo buildUpdaterStatus(UpgradeManifest manifest) {
        UpdaterStatusVo updaterStatus = updaterClient.detect();
        if (manifest == null || manifest.getUpdater() == null) {
            return updaterStatus;
        }
        String latestUpdaterVersion = StrUtil.trimToNull(manifest.getUpdater().getVersion());
        if (StrUtil.isBlank(latestUpdaterVersion)) {
            return updaterStatus;
        }
        updaterStatus.setLatestVersion(latestUpdaterVersion);
        if (StrUtil.isNotBlank(updaterStatus.getVersion())) {
            updaterStatus.setHasUpdate(VersionCompareUtil.isNewer(latestUpdaterVersion, updaterStatus.getVersion()));
        }
        if (Objects.equals(updaterStatus.getStatus(), UpdaterClient.STATUS_INCOMPATIBLE)) {
            updaterStatus.setHasUpdate(true);
        }
        return updaterStatus;
    }

    @Override
    public String startUpgrade() {
        String currentVersion = installedProductVersion();
        UpdaterStatusVo updater = updaterClient.detect();
        if (Objects.equals(updater.getStatus(), UpdaterClient.STATUS_INCOMPATIBLE)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.14",
                    updater.getProtocolVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.7"));
        }
        if (!updater.isReady()) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.15", updater.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.8"));
        }
        ManifestSnapshot snapshot = loadManifestSnapshot(true);
        UpgradeManifest manifest = snapshot.manifest;
        if (manifest == null || StrUtil.isBlank(manifest.getProductVersion())) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.16", snapshot.error));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.9"));
        }
        if (!VersionCompareUtil.isNewer(manifest.getProductVersion(), currentVersion)) {
            log.info(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.17",
                    currentVersion,
                    manifest.getProductVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.10"));
        }
        String latestUpdaterVersion = manifest.getUpdater() == null
                ? null
                : StrUtil.trimToNull(manifest.getUpdater().getVersion());
        boolean updaterVersionBehind = StrUtil.isNotBlank(latestUpdaterVersion)
                && StrUtil.isNotBlank(updater.getVersion())
                && VersionCompareUtil.isNewer(latestUpdaterVersion, updater.getVersion());
        if (updaterVersionBehind || Objects.equals(updater.getStatus(), UpdaterClient.STATUS_INCOMPATIBLE)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.18",
                    updater.getVersion(),
                    latestUpdaterVersion,
                    updater.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.7"));
        }
        String minimumVersion = StrUtil.trimToNull(manifest.getMinimumVersion());
        if (StrUtil.isNotBlank(minimumVersion) && VersionCompareUtil.isNewer(minimumVersion, currentVersion)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.19",
                    currentVersion,
                    minimumVersion,
                    manifest.getProductVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.11"));
        }
        JSONObject task = buildTask("UPGRADE", currentVersion, manifest.getProductVersion());
        task.put("manifestUrl", snapshot.sourceUrl);
        task.put("buildFromSource", true);
        updaterClient.submitTask(task);
        log.info(Messages.get(
                "log.application_core.upgrade.service.impl.system_upgrade_service_impl.20",
                currentVersion,
                manifest.getProductVersion()));
        return StrUtil.format("升级任务已受理：{} → {}", currentVersion, manifest.getProductVersion());
    }

    @Override
    public String cancelUpgrade() {
        updaterClient.cancelVersionTask();
        return "取消请求已提交";
    }

    @Override
    public String startUpdaterUpgrade() {
        UpdaterStatusVo updater = updaterClient.detect();
        boolean incompatible = Objects.equals(updater.getStatus(), UpdaterClient.STATUS_INCOMPATIBLE);
        if (!updater.isReady() && !incompatible) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.21", updater.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.8"));
        }
        ManifestSnapshot snapshot = loadManifestSnapshot(true);
        UpgradeManifest manifest = snapshot.manifest;
        String latestUpdaterVersion = null;
        if (manifest != null && manifest.getUpdater() != null) {
            latestUpdaterVersion = StrUtil.trimToNull(manifest.getUpdater().getVersion());
        }
        if (StrUtil.isBlank(latestUpdaterVersion)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.22", snapshot.error));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.9"));
        }
        if (StrUtil.isBlank(updater.getVersion())
                || (!incompatible && !VersionCompareUtil.isNewer(latestUpdaterVersion, updater.getVersion()))) {
            log.info(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.23",
                    updater.getVersion(),
                    latestUpdaterVersion));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.12"));
        }
        if (CollectionUtil.isEmpty(manifest.getUpdater().getPackages())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.24"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.13"));
        }
        JSONObject task = buildTask("UPDATER_UPGRADE", updater.getVersion(), latestUpdaterVersion);
        task.put("manifestUrl", snapshot.sourceUrl);
        task.put("downloadUrl", manifest.getUpdater().getDownloadUrl());
        updaterClient.submitTask(task);
        log.info(Messages.get(
                "log.application_core.upgrade.service.impl.system_upgrade_service_impl.25",
                updater.getVersion(),
                latestUpdaterVersion));
        return StrUtil.format("升级器升级任务已受理：{} → {}", updater.getVersion(), latestUpdaterVersion);
    }

    private String submitDeploymentConfigTask(String action, DeploymentConfigSaveDto saveDto) {
        String currentVersion = installedProductVersion();
        if (Objects.isNull(saveDto)) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.26"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.14"),
                    HttpStatus.BAD_REQUEST);
        }
        JSONObject values = buildDeploymentConfigValues(saveDto);
        if ("CONFIG_APPLY".equals(action) && values.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.15"),
                    HttpStatus.BAD_REQUEST);
        }
        requireConfigCapableUpdater();
        JSONObject task = buildTask(action, currentVersion, currentVersion);
        if (Objects.nonNull(saveDto.getConfigPath())) {
            task.put("configPath", saveDto.getConfigPath().trim());
        }
        task.put("configValues", values);
        updaterClient.submitTask(task);
        log.info(Messages.get(
                "log.application_core.upgrade.service.impl.system_upgrade_service_impl.27", action, values.keySet()));
        return Objects.equals(action, "CONFIG_VALIDATE") ? "配置校验任务已受理" : "配置应用任务已受理";
    }

    private void requireConfigCapableUpdater() {
        UpdaterStatusVo updater = updaterClient.detect();
        if (!updater.isReady() || Objects.isNull(updater.getDeploymentConfig())) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.28",
                    updater.getStatus(),
                    updater.getProtocolVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.7"));
        }
    }

    private JSONObject buildDeploymentConfigValues(DeploymentConfigSaveDto dto) {
        JSONObject values = new JSONObject();
        putDeploymentValue(values, "HTTP_PORT", dto.getHttpPort(), false);
        putDeploymentValue(values, "ADMIN_PORT", dto.getAdminPort(), false);
        putDeploymentValue(values, "BACKEND_PORT", dto.getBackendPort(), false);
        putDeploymentValue(values, "DATA_ROOT", dto.getDataRoot(), false);
        putDeploymentValue(values, "MYSQL_ROOT_PASSWORD", dto.getMysqlRootPassword(), true);
        putDeploymentValue(values, "MYSQL_PORT", dto.getMysqlPort(), false);
        putDeploymentValue(values, "DB_HOST", dto.getDbHost(), false);
        putDeploymentValue(values, "DB_PORT", dto.getDbPort(), false);
        putDeploymentValue(values, "DB_NAME", dto.getDbName(), false);
        putDeploymentValue(values, "DB_USERNAME", dto.getDbUsername(), false);
        putDeploymentValue(values, "DB_PASSWORD", dto.getDbPassword(), true);
        putDeploymentValue(values, "REDIS_HOST", dto.getRedisHost(), false);
        putDeploymentValue(values, "REDIS_PORT", dto.getRedisPort(), false);
        putDeploymentValue(values, "REDIS_USERNAME", dto.getRedisUsername(), false);
        if (Boolean.TRUE.equals(dto.getClearRedisPassword())) {
            values.put("REDIS_PASSWORD", "");
        } else {
            putDeploymentValue(values, "REDIS_PASSWORD", dto.getRedisPassword(), true);
        }
        putDeploymentValue(values, "REDIS_DATABASE", dto.getRedisDatabase(), false);
        putDeploymentValue(values, "TOKEN_SECRET", dto.getTokenSecret(), true);
        putDeploymentValue(values, "JAVA_OPTS", dto.getJavaOpts(), false);
        putDeploymentValue(values, "DEPENDENCY_INSTALL_MODE", dto.getDependencyInstallMode(), false);
        putDeploymentValue(values, "DEPENDENCY_REGION", dto.getDependencyRegion(), false);
        putDeploymentValue(values, "DOCKER_MIRRORS", dto.getDockerMirrors(), false);
        putDeploymentValue(values, "COMPOSE_PROFILES", dto.getComposeProfiles(), false);
        putDeploymentValue(values, "ROCKETMQ_ENABLED", dto.getRocketmqEnabled(), false);
        putDeploymentValue(values, "ROCKETMQ_NAMESERVER", dto.getRocketmqNameserver(), false);
        putDeploymentValue(values, "ROCKETMQ_FLUSH_DISK_TYPE", dto.getRocketmqFlushDiskType(), false);
        if (Boolean.TRUE.equals(dto.getClearRocketmqCredentials())) {
            values.put("ROCKETMQ_ACCESS_KEY", "");
            values.put("ROCKETMQ_SECRET_KEY", "");
        } else {
            putDeploymentValue(values, "ROCKETMQ_ACCESS_KEY", dto.getRocketmqAccessKey(), true);
            putDeploymentValue(values, "ROCKETMQ_SECRET_KEY", dto.getRocketmqSecretKey(), true);
        }
        putDeploymentValue(values, "HTTPS_ENABLED", dto.getHttpsEnabled(), false);
        putDeploymentValue(values, "HTTPS_PORT", dto.getHttpsPort(), false);
        putDeploymentValue(values, "HTTPS_PUBLIC_DOMAIN", dto.getHttpsPublicDomain(), false);
        putDeploymentValue(values, "HTTPS_ADMIN_DOMAIN", dto.getHttpsAdminDomain(), false);
        putDeploymentValue(values, "HTTPS_CERT_PATH", dto.getHttpsCertPath(), false);
        putDeploymentValue(values, "HTTPS_KEY_PATH", dto.getHttpsKeyPath(), false);
        putDeploymentValue(values, "MYSQL_BUFFER_POOL", dto.getMysqlBufferPool(), false);
        putDeploymentValue(values, "MYSQL_MAX_CONNECTIONS", dto.getMysqlMaxConnections(), false);
        putDeploymentValue(values, "REDIS_MAXMEMORY", dto.getRedisMaxmemory(), false);
        putDeploymentValue(values, "REDIS_MAXMEMORY_POLICY", dto.getRedisMaxmemoryPolicy(), false);
        putDeploymentValue(values, "WEB_NODE_OPTIONS", dto.getWebNodeOptions(), false);
        putDeploymentValue(values, "MQ_NAMESRV_JAVA_OPTS", dto.getMqNamesrvJavaOpts(), false);
        putDeploymentValue(values, "MQ_BROKER_JAVA_OPTS", dto.getMqBrokerJavaOpts(), false);
        return values;
    }

    private void putDeploymentValue(JSONObject values, String key, String value, boolean secret) {
        if (Objects.isNull(value)) {
            return;
        }
        String normalized = value.trim();
        if (secret && StrUtil.isBlank(normalized)) {
            return;
        }
        values.put(key, normalized);
    }

    @Override
    public String rollback(RollbackRequestDto requestDto) {
        String currentVersion = installedProductVersion();
        if (Objects.isNull(requestDto) || StrUtil.isBlank(requestDto.getTargetVersion())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.29"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.16"));
        }
        UpdaterStatusVo updater = updaterClient.detect();
        if (!updater.isReady()) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.30", updater.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.8"));
        }
        if (StrUtil.isNotBlank(requestDto.getBackupId())) {
            String id = requestDto.getBackupId();
            if (!id.matches("[0-9]{14}\\.[0-9]{9}-(upgrade|rollback)-[A-Za-z0-9._-]+")) {
                throw new ServiceException(
                        Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.17"));
            }
            JSONObject task = buildTask(
                    "ROLLBACK", currentVersion, requestDto.getTargetVersion().trim());
            task.put("backupId", id);
            updaterClient.submitTask(task);
            return "本机备份恢复任务已受理";
        }
        ManifestSnapshot snapshot = loadManifestSnapshot(true);
        UpgradeManifest.RollbackRelease release = findRollbackRelease(
                snapshot.manifest, requestDto.getTargetVersion().trim());
        if (Objects.isNull(release)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.31",
                    requestDto.getTargetVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.18"));
        }
        if (!VersionCompareUtil.isNewer(currentVersion, release.getVersion())) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.32",
                    currentVersion,
                    release.getVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.18"));
        }
        if (!Boolean.TRUE.equals(release.getDatabaseCompatible()) && StrUtil.isBlank(release.getDatabaseRollback())) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.33", release.getVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.19"));
        }
        if (!isHttpsUrl(StrUtil.trimToEmpty(release.getPackageUrl()))
                || StrUtil.isBlank(release.getSha256())
                || !release.getSha256().matches("(?i)^[0-9a-f]{64}$")) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.34", release.getVersion()));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.20"));
        }
        JSONObject task = buildTask("ROLLBACK", currentVersion, release.getVersion());
        task.put("manifestUrl", snapshot.sourceUrl);
        task.put("packageUrl", release.getPackageUrl());
        task.put("sha256", release.getSha256());
        task.put("databaseCompatible", release.getDatabaseCompatible());
        task.put("databaseRollback", release.getDatabaseRollback());
        task.put("backupRequired", true);
        updaterClient.submitTask(task);
        log.info(Messages.get(
                "log.application_core.upgrade.service.impl.system_upgrade_service_impl.35",
                currentVersion,
                release.getVersion()));
        return StrUtil.format("回退任务已受理：{} → {}", currentVersion, release.getVersion());
    }

    @Override
    public JSONObject getVersionBackups() {
        return updaterClient.readVersionBackups();
    }

    @Override
    public String saveVersionBackupSettings(UpgradeSourceSaveDto saveDto) {
        String currentVersion = installedProductVersion();
        if (saveDto == null
                || StrUtil.isBlank(saveDto.getBackupDir())
                || saveDto.getKeepBackups() == null
                || saveDto.getKeepBackups() < UpgradeConfigKeys.MIN_KEEP_BACKUPS
                || saveDto.getKeepBackups() > UpgradeConfigKeys.MAX_KEEP_BACKUPS) {
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.21"));
        }
        if (!updaterClient.detect().isReady()
                || updaterClient.readVersionBackups().isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.22"));
        }
        JSONObject task = buildTask("BACKUP_SETTINGS", currentVersion, currentVersion);
        task.put("backupDir", saveDto.getBackupDir().trim());
        task.put("keepBackups", saveDto.getKeepBackups());
        updaterClient.submitTask(task);
        return "已提交备份设置校验";
    }

    private UpgradeManifest.RollbackRelease findRollbackRelease(UpgradeManifest manifest, String targetVersion) {
        if (Objects.isNull(manifest) || manifest.getRollbackReleases() == null) {
            return null;
        }
        return manifest.getRollbackReleases().stream()
                .filter(item -> Objects.equals(targetVersion, item.getVersion()))
                .findFirst()
                .orElse(null);
    }

    private JSONObject buildTask(String action, String sourceVersion, String targetVersion) {
        JSONObject task = new JSONObject();
        task.put("schemaVersion", 1);
        task.put("taskId", UUID.randomUUID().toString());
        task.put("action", action);
        task.put("sourceVersion", sourceVersion);
        task.put("targetVersion", targetVersion);
        task.put("requestedAt", DateUtils.getTime());
        return task;
    }

    private int resolveKeepBackups() {
        String raw = StrUtil.trimToNull(readUpgradeConfig().get(UpgradeConfigKeys.KEY_KEEP_BACKUPS));
        if (Objects.isNull(raw)) {
            return UpgradeConfigKeys.DEFAULT_KEEP_BACKUPS;
        }
        try {
            int value = Integer.parseInt(raw);
            if (value < UpgradeConfigKeys.MIN_KEEP_BACKUPS || value > UpgradeConfigKeys.MAX_KEEP_BACKUPS) {
                return UpgradeConfigKeys.DEFAULT_KEEP_BACKUPS;
            }
            return value;
        } catch (NumberFormatException e) {
            return UpgradeConfigKeys.DEFAULT_KEEP_BACKUPS;
        }
    }

    @Override
    public UpgradeSourceSettingVo getUpgradeSource() {
        Map<String, String> upgradeConfig = readUpgradeConfig();
        UpgradeSourceSettingVo vo = new UpgradeSourceSettingVo();
        vo.setManifestUrl(resolveManifestUrl());
        vo.setUpdaterDownloadUrl(resolveUpdaterDownloadUrl(upgradeConfig));
        String healthFile = StrUtil.trimToNull(upgradeConfig.get(UpgradeConfigKeys.KEY_UPDATER_HEALTH_FILE));
        vo.setUpdaterHealthFile(
                Objects.isNull(healthFile) ? UpgradeConfigKeys.DEFAULT_UPDATER_HEALTH_FILE : healthFile);
        String taskFile = StrUtil.trimToNull(upgradeConfig.get(UpgradeConfigKeys.KEY_UPDATER_TASK_FILE));
        vo.setUpdaterTaskFile(Objects.isNull(taskFile) ? UpgradeConfigKeys.DEFAULT_UPDATER_TASK_FILE : taskFile);
        vo.setReleaseChannel(resolveReleaseChannel());
        vo.setKeepBackups(resolveKeepBackups());
        return vo;
    }

    @Override
    public void saveUpgradeSource(UpgradeSourceSaveDto saveDto) {
        if (Objects.isNull(saveDto)) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.36"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.14"));
        }
        String releaseChannel = StrUtil.trimToNull(saveDto.getReleaseChannel());
        if (Objects.nonNull(releaseChannel)
                && !Objects.equals(releaseChannel, UpgradeConfigKeys.CHANNEL_STABLE)
                && !Objects.equals(releaseChannel, UpgradeConfigKeys.CHANNEL_ALL)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.37", releaseChannel));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.23"));
        }
        int keepBackups = Objects.isNull(saveDto.getKeepBackups())
                ? UpgradeConfigKeys.DEFAULT_KEEP_BACKUPS
                : saveDto.getKeepBackups();
        if (keepBackups < UpgradeConfigKeys.MIN_KEEP_BACKUPS || keepBackups > UpgradeConfigKeys.MAX_KEEP_BACKUPS) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.38", keepBackups));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.24"));
        }
        if (Objects.nonNull(saveDto.getManifestUrl())) {
            String manifestUrl = saveDto.getManifestUrl().trim();
            if (StrUtil.isNotBlank(manifestUrl) && !isHttpsUrl(manifestUrl)) {
                log.error(Messages.get(
                        "log.application_core.upgrade.service.impl.system_upgrade_service_impl.39", manifestUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.25"));
            }
            if (RightHandManifestPolicy.isLegacyAidStudioUrl(manifestUrl)) {
                log.error(Messages.get(
                        "log.application_core.upgrade.service.impl.system_upgrade_service_impl.55", manifestUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.29"));
            }
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE, UpgradeConfigKeys.KEY_MANIFEST_URL, manifestUrl);
        }
        if (Objects.nonNull(saveDto.getUpdaterDownloadUrl())) {
            String updaterDownloadUrl = saveDto.getUpdaterDownloadUrl().trim();
            if (StrUtil.isNotBlank(updaterDownloadUrl) && !isHttpsUrl(updaterDownloadUrl)) {
                log.error(Messages.get(
                        "log.application_core.upgrade.service.impl.system_upgrade_service_impl.40",
                        updaterDownloadUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.26"));
            }
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE,
                    UpgradeConfigKeys.KEY_UPDATER_DOWNLOAD_URL,
                    updaterDownloadUrl);
        }
        if (Objects.nonNull(saveDto.getUpdaterHealthFile())) {
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE,
                    UpgradeConfigKeys.KEY_UPDATER_HEALTH_FILE,
                    saveDto.getUpdaterHealthFile().trim());
        }
        if (Objects.nonNull(saveDto.getUpdaterTaskFile())) {
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE,
                    UpgradeConfigKeys.KEY_UPDATER_TASK_FILE,
                    saveDto.getUpdaterTaskFile().trim());
        }
        if (Objects.nonNull(releaseChannel)) {
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE, UpgradeConfigKeys.KEY_RELEASE_CHANNEL, releaseChannel);
        }
        rightHandConfigService.upsertConfigValue(
                UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE,
                UpgradeConfigKeys.KEY_KEEP_BACKUPS,
                String.valueOf(keepBackups));
        manifestCache.set(null);
    }

    @Override
    public OfficialGatewaySettingVo getOfficialGatewaySetting() {
        OfficialGatewayConfig config = officialGatewayConfigProvider.getConfig();
        OfficialGatewaySettingVo vo = new OfficialGatewaySettingVo();
        vo.setEnabled(config.isEnabled());
        vo.setBaseUrl(config.getBaseUrl());
        vo.setHasApiKey(StrUtil.isNotBlank(config.getApiKey()));
        vo.setApiKeyMasked(maskSecret(config.getApiKey()));
        vo.setExcludedModelIds(
                CollectionUtil.isEmpty(config.getExcludedModelIds())
                        ? List.of()
                        : config.getExcludedModelIds().stream().sorted().collect(Collectors.toList()));
        vo.setExcludedProviderIds(
                CollectionUtil.isEmpty(config.getExcludedProviderIds())
                        ? List.of()
                        : config.getExcludedProviderIds().stream().sorted().collect(Collectors.toList()));
        return vo;
    }

    @Override
    public void saveOfficialGateway(OfficialGatewaySaveDto saveDto) {
        if (Objects.isNull(saveDto)) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.41"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.14"));
        }
        boolean enabled = Boolean.TRUE.equals(saveDto.getEnabled());
        String baseUrl = StrUtil.trimToEmpty(saveDto.getBaseUrl());
        if (enabled && StrUtil.isBlank(baseUrl)) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.42"));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_provider_service_impl.5"));
        }
        if (StrUtil.isNotBlank(baseUrl) && !isHttpUrl(baseUrl)) {
            log.error(
                    Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.43", baseUrl));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.27"));
        }
        rightHandConfigService.upsertConfigValue(
                UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY,
                UpgradeConfigKeys.KEY_GATEWAY_ENABLED,
                String.valueOf(enabled));
        rightHandConfigService.upsertConfigValue(
                UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY, UpgradeConfigKeys.KEY_GATEWAY_BASE_URL, baseUrl);
        if (StrUtil.isNotBlank(saveDto.getApiKey())) {
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY,
                    UpgradeConfigKeys.KEY_GATEWAY_API_KEY,
                    saveDto.getApiKey().trim());
        }
        if (Objects.nonNull(saveDto.getExcludedModelIds())) {
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY,
                    UpgradeConfigKeys.KEY_GATEWAY_EXCLUDED_MODEL_IDS,
                    joinIds(saveDto.getExcludedModelIds()));
        }
        if (Objects.nonNull(saveDto.getExcludedProviderIds())) {
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY,
                    UpgradeConfigKeys.KEY_GATEWAY_EXCLUDED_PROVIDER_IDS,
                    joinIds(saveDto.getExcludedProviderIds()));
        }
        officialGatewayConfigProvider.refresh();
    }

    private String joinIds(List<Long> ids) {
        return ids.stream()
                .filter(Objects::nonNull)
                .filter(id -> id > 0)
                .distinct()
                .sorted()
                .map(String::valueOf)
                .collect(Collectors.joining(","));
    }

    @Override
    public OfficialApiStatusVo fetchOfficialApi() {
        ManifestSnapshot snapshot = loadManifestSnapshot(true);
        if (snapshot.manifest == null) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.44", snapshot.error));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.9"));
        }
        return buildOfficialApiStatus(snapshot.manifest);
    }

    @Override
    public OfficialApiStatusVo applyOfficialApi() {
        OfficialApiStatusVo status = fetchOfficialApi();
        if (StrUtil.isBlank(status.getRemoteBaseUrl())) {
            log.error(Messages.get("log.application_core.upgrade.service.impl.system_upgrade_service_impl.45"));
            throw new ServiceException(
                    Messages.get("error.application_core.upgrade.service.impl.system_upgrade_service_impl.28"));
        }
        rightHandConfigService.upsertConfigValue(
                UpgradeConfigKeys.CATEGORY_OFFICIAL_GATEWAY,
                UpgradeConfigKeys.KEY_GATEWAY_BASE_URL,
                status.getRemoteBaseUrl());
        officialGatewayConfigProvider.refresh();
        status.setLocalBaseUrl(status.getRemoteBaseUrl());
        status.setChanged(false);
        return status;
    }

    private OfficialApiStatusVo buildOfficialApiStatus(UpgradeManifest manifest) {
        OfficialApiStatusVo status = new OfficialApiStatusVo();
        String remote = null;
        if (manifest != null && manifest.getOfficialApi() != null) {
            remote = StrUtil.trimToNull(manifest.getOfficialApi().getBaseUrl());
            status.setWebsiteUrl(StrUtil.trimToNull(manifest.getOfficialApi().getWebsiteUrl()));
        }
        String local =
                StrUtil.trimToNull(officialGatewayConfigProvider.getConfig().getBaseUrl());
        status.setRemoteBaseUrl(remote);
        status.setLocalBaseUrl(local);
        status.setChanged(StrUtil.isNotBlank(remote) && !Objects.equals(remote, local));
        return status;
    }

    private ManifestSnapshot loadManifestSnapshot(boolean forceRefresh) {
        long now = System.currentTimeMillis();
        ManifestSnapshot cached = manifestCache.get();
        if (!forceRefresh && cached != null && (now - cached.fetchedAtMs) < resolveSnapshotTtl(cached)) {
            return cached;
        }
        ManifestSnapshot fresh = fetchManifest();
        manifestCache.set(fresh);
        return fresh;
    }

    private long resolveSnapshotTtl(ManifestSnapshot snapshot) {
        return Objects.nonNull(snapshot.manifest) ? MANIFEST_CACHE_TTL_MS : MANIFEST_ERROR_TTL_MS;
    }

    private ManifestSnapshot fetchManifest() {
        long now = System.currentTimeMillis();
        String checkedAt = DateUtils.getTime();
        String configured = StrUtil.trimToNull(readUpgradeConfig().get(UpgradeConfigKeys.KEY_MANIFEST_URL));
        if (Objects.isNull(configured)) {
            return new ManifestSnapshot(null, "未配置 RightHand 更新源", checkedAt, now);
        }
        if (RightHandManifestPolicy.isLegacyAidStudioUrl(configured)) {
            log.warn(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.53", configured));
            return new ManifestSnapshot(null, "已忽略旧 AID Studio 更新源，请配置 RightHand 更新源", checkedAt, now);
        }
        ManifestSnapshot root = fetchManifestFrom(configured);
        if (Objects.isNull(root.manifest)) {
            return finishSnapshot(root);
        }
        UpgradeManifest selected = selectByReleaseChannel(root.manifest);
        return finishSnapshot(
                new ManifestSnapshot(selected, root.error, root.checkedAt, root.fetchedAtMs, root.sourceUrl, false));
    }

    private UpgradeManifest selectByReleaseChannel(UpgradeManifest root) {
        UpgradeManifest stable = toStableRelease(root);
        if (!Objects.equals(resolveReleaseChannel(), UpgradeConfigKeys.CHANNEL_ALL)) {
            return stable;
        }
        UpgradeManifest beta = toBetaRelease(root);
        if (Objects.isNull(beta)
                || StrUtil.isBlank(beta.getProductVersion())
                || !RightHandManifestPolicy.isRightHandManifest(beta)) {
            return stable;
        }
        if (VersionCompareUtil.isNewer(beta.getProductVersion(), stable.getProductVersion())) {
            return beta;
        }
        return stable;
    }

    private UpgradeManifest toStableRelease(UpgradeManifest root) {
        UpgradeManifest stable = copyReleaseFields(root);
        if (Objects.isNull(stable.getChannel())) {
            stable.setChannel(UpgradeConfigKeys.CHANNEL_STABLE);
        }
        return stable;
    }

    private UpgradeManifest toBetaRelease(UpgradeManifest root) {
        if (Objects.isNull(root) || Objects.isNull(root.getBeta())) {
            return null;
        }
        UpgradeManifest beta = copyReleaseFields(root.getBeta());
        if (StrUtil.isBlank(beta.getProductVersion())) {
            return null;
        }
        if (StrUtil.isBlank(beta.getChannel())) {
            beta.setChannel("beta");
        }
        if (StrUtil.isBlank(beta.getDocsUrl())) {
            beta.setDocsUrl(root.getDocsUrl());
        }
        if (StrUtil.isBlank(beta.getPromptDocsUrl())) {
            beta.setPromptDocsUrl(root.getPromptDocsUrl());
        }
        if (Objects.isNull(beta.getOfficialApi()) && Objects.nonNull(root.getOfficialApi())) {
            beta.setOfficialApi(root.getOfficialApi());
        }
        if (StrUtil.isBlank(beta.getProduct())) {
            beta.setProduct(root.getProduct());
        }
        if (Objects.isNull(beta.getSchemaVersion())) {
            beta.setSchemaVersion(root.getSchemaVersion());
        }
        return beta;
    }

    private UpgradeManifest copyReleaseFields(UpgradeManifest source) {
        UpgradeManifest copy = new UpgradeManifest();
        if (Objects.isNull(source)) {
            return copy;
        }
        copy.setSchemaVersion(source.getSchemaVersion());
        copy.setProduct(source.getProduct());
        copy.setProductVersion(source.getProductVersion());
        copy.setChannel(source.getChannel());
        copy.setPublishedAt(source.getPublishedAt());
        copy.setMinimumVersion(source.getMinimumVersion());
        copy.setReleaseNotes(source.getReleaseNotes());
        copy.setPackageUrl(source.getPackageUrl());
        copy.setPackageSha256(source.getPackageSha256());
        copy.setSourceBuild(source.getSourceBuild());
        copy.setComponentRelease(source.getComponentRelease());
        copy.setReleasePages(source.getReleasePages());
        copy.setDocsUrl(source.getDocsUrl());
        copy.setPromptDocsUrl(source.getPromptDocsUrl());
        copy.setOfficialApi(source.getOfficialApi());
        copy.setUpdater(source.getUpdater());
        copy.setRollbackReleases(source.getRollbackReleases());
        return copy;
    }

    private ManifestSnapshot finishSnapshot(ManifestSnapshot snapshot) {
        if (Objects.nonNull(snapshot.manifest)) {
            cacheDocLinks(snapshot.manifest);
        }
        return snapshot;
    }

    private ManifestSnapshot fetchManifestFrom(String manifestUrl) {
        long now = System.currentTimeMillis();
        String checkedAt = DateUtils.getTime();
        if (StrUtil.isBlank(manifestUrl)) {
            return new ManifestSnapshot(null, "未配置 RightHand 更新源", checkedAt, now);
        }
        if (!isHttpsUrl(manifestUrl)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.47", manifestUrl));
            return new ManifestSnapshot(null, "更新地址格式错误", checkedAt, now);
        }
        String body;
        try {
            body = manifestBodyFetcher.fetch(manifestUrl);
        } catch (ManifestHttpStatusException ex) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.48",
                    manifestUrl,
                    ex.statusCode()));
            return new ManifestSnapshot(null, "更新源响应异常(" + ex.statusCode() + ")", checkedAt, now, manifestUrl, true);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.upgrade.service.impl.system_upgrade_service_impl.52", manifestUrl),
                    e);
            return new ManifestSnapshot(null, "更新源访问失败", checkedAt, now, manifestUrl, true);
        }
        if (StrUtil.isBlank(body) || body.length() > MAX_MANIFEST_BYTES) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.49",
                    manifestUrl,
                    body == null ? 0 : body.length()));
            return new ManifestSnapshot(null, "更新清单内容非法", checkedAt, now);
        }
        if (!ManifestSignatureVerifier.verify(body, manifestPublicKey)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.50", manifestUrl));
            return new ManifestSnapshot(null, "更新清单签名无效", checkedAt, now);
        }
        UpgradeManifest manifest = JSON.parseObject(body, UpgradeManifest.class);
        if (manifest == null || StrUtil.isBlank(manifest.getProductVersion())) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.51", manifestUrl));
            return new ManifestSnapshot(null, "更新清单缺少版本号", checkedAt, now);
        }
        if (!RightHandManifestPolicy.isRightHandManifest(manifest)) {
            log.error(Messages.get(
                    "log.application_core.upgrade.service.impl.system_upgrade_service_impl.54",
                    manifestUrl,
                    manifest.getProduct()));
            return new ManifestSnapshot(null, "更新清单不属于 RightHand，已忽略", checkedAt, now);
        }
        return new ManifestSnapshot(manifest, null, checkedAt, now, manifestUrl, false);
    }

    private String fetchManifestBody(String manifestUrl) throws Exception {
        try (HttpResponse response = HttpRequest.get(manifestUrl)
                .timeout(FETCH_TIMEOUT_MS)
                .setFollowRedirects(true)
                .header("Accept", "application/json")
                .execute()) {
            if (!response.isOk()) {
                throw new ManifestHttpStatusException(response.getStatus());
            }
            return response.body();
        }
    }

    private String resolveReleaseChannel() {
        String configured = StrUtil.trimToNull(readUpgradeConfig().get(UpgradeConfigKeys.KEY_RELEASE_CHANNEL));
        return Objects.equals(configured, UpgradeConfigKeys.CHANNEL_ALL)
                ? UpgradeConfigKeys.CHANNEL_ALL
                : UpgradeConfigKeys.CHANNEL_STABLE;
    }

    private Map<String, String> readUpgradeConfig() {
        try {
            return configService.getConfigValues(UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE);
        } catch (Exception e) {
            return Map.of();
        }
    }

    private String resolveManifestUrl() {
        String configured = StrUtil.trimToNull(readUpgradeConfig().get(UpgradeConfigKeys.KEY_MANIFEST_URL));
        if (Objects.isNull(configured) || RightHandManifestPolicy.isLegacyAidStudioUrl(configured)) {
            return null;
        }
        return configured;
    }

    private String resolveUpdaterDownloadUrl(Map<String, String> upgradeConfig) {
        String configured = StrUtil.trimToNull(upgradeConfig.get(UpgradeConfigKeys.KEY_UPDATER_DOWNLOAD_URL));
        return RightHandManifestPolicy.isLegacyAidStudioUrl(configured) ? null : configured;
    }

    private boolean isHttpUrl(String url) {
        String lower = url.toLowerCase();
        return lower.startsWith("http://") || lower.startsWith("https://");
    }

    private boolean isHttpsUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return false;
        }
        try {
            URI uri = URI.create(url);
            return Objects.equals("https", uri.getScheme())
                    && StrUtil.isNotBlank(uri.getHost())
                    && Objects.isNull(uri.getUserInfo());
        } catch (IllegalArgumentException e) {
            return false;
        }
    }

    private String maskSecret(String value) {
        if (StrUtil.isBlank(value)) {
            return null;
        }
        if (value.length() > 8) {
            return value.substring(0, 4) + "****" + value.substring(value.length() - 4);
        }
        return "****";
    }

    private static final class ManifestSnapshot {

        private final UpgradeManifest manifest;
        private final String error;
        private final String checkedAt;
        private final long fetchedAtMs;
        private final String sourceUrl;
        private final boolean transportFailure;

        private ManifestSnapshot(UpgradeManifest manifest, String error, String checkedAt, long fetchedAtMs) {
            this(manifest, error, checkedAt, fetchedAtMs, null, false);
        }

        private ManifestSnapshot(
                UpgradeManifest manifest,
                String error,
                String checkedAt,
                long fetchedAtMs,
                String sourceUrl,
                boolean transportFailure) {
            this.manifest = manifest;
            this.error = error;
            this.checkedAt = checkedAt;
            this.fetchedAtMs = fetchedAtMs;
            this.sourceUrl = sourceUrl;
            this.transportFailure = transportFailure;
        }
    }
}
