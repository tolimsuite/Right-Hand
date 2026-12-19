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
import cn.tolim.righthand.application.core.upgrade.util.VersionCompareUtil;
import cn.tolim.righthand.communal.constant.CacheConstants;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.integration.core.service.ConfigService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.constant.HttpStatus;
import cn.tolim.righthand.support.exception.ServiceException;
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
    private static final int GITHUB_FALLBACK_TIMEOUT_MS = 15_000;
    private static final String OFFICIAL_GITHUB_MANIFEST_URL =
            "https://raw.githubusercontent.com/gzxx-2025/aid-studio/master/release/latest.json";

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
            log.debug("读取受管安装的产品版本记录失败", ex);
        }
        return packagedProductVersion;
    }

    @Value("${right-hand.upgrade.manifest-public-key:}")
    private String manifestPublicKey;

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

        String updaterDownloadUrl = StrUtil.trimToNull(upgradeConfig.get(UpgradeConfigKeys.KEY_UPDATER_DOWNLOAD_URL));
        if (Objects.isNull(updaterDownloadUrl)) {
            updaterDownloadUrl = UpgradeConfigKeys.DEFAULT_UPDATER_DOWNLOAD_URL;
        }
        UpgradeManifest manifest = snapshot.manifest;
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
            log.error("检测在线升级服务器资源失败", e);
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
        DocLinksVo cached = readDocLinksCache();
        if (Objects.nonNull(cached)) {
            return withDocLinkDefaults(cached);
        }
        ManifestSnapshot snapshot = manifestCache.get();
        if (Objects.nonNull(snapshot) && Objects.nonNull(snapshot.manifest)) {
            return withDocLinkDefaults(cacheDocLinks(snapshot.manifest));
        }
        return withDocLinkDefaults(new DocLinksVo());
    }

    private DocLinksVo readDocLinksCache() {
        try {
            return redisCache.getCacheObject(CacheConstants.UPGRADE_DOC_LINKS_KEY);
        } catch (Exception e) {
            log.error("读取教程地址缓存失败", e);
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
            log.error("刷新教程地址缓存失败", e);
        }
        return links;
    }

    private DocLinksVo withDocLinkDefaults(DocLinksVo links) {
        if (StrUtil.isBlank(links.getDocsUrl())) {
            links.setDocsUrl(UpgradeConfigKeys.DEFAULT_DOCS_URL);
        }
        if (StrUtil.isBlank(links.getPromptDocsUrl())) {
            links.setPromptDocsUrl(UpgradeConfigKeys.DEFAULT_PROMPT_DOCS_URL);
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
            log.error("读取部署配置失败, 升级器状态={}, protocol={}", updater.getStatus(), updater.getProtocolVersion());
            throw new ServiceException("部署配置不可用");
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
        log.info("已受理部署配置恢复任务");
        return "配置恢复任务已受理";
    }

    @Override
    public String testDeploymentConfig(DeploymentConfigTestDto testDto) {
        String currentVersion = installedProductVersion();
        requireConfigCapableUpdater();
        if (Objects.isNull(testDto) || CollectionUtil.isEmpty(testDto.getTargets())) {
            log.error("提交配置诊断失败, 诊断项为空");
            throw new ServiceException("请选择检测项");
        }
        Set<String> allowedTargets = Set.of("config", "dns", "certificate", "https", "mysql", "redis", "rocketmq");
        List<String> targets = testDto.getTargets().stream()
                .filter(Objects::nonNull)
                .map(String::trim)
                .map(String::toLowerCase)
                .distinct()
                .collect(Collectors.toList());
        if (targets.isEmpty() || !allowedTargets.containsAll(targets)) {
            log.error("提交配置诊断失败, 诊断项非法");
            throw new ServiceException("检测项目错误");
        }
        JSONObject task = buildTask("CONFIG_TEST", currentVersion, currentVersion);
        if (Objects.nonNull(testDto.getConfigPath())) {
            task.put("configPath", testDto.getConfigPath().trim());
        }
        task.put("configValues", buildDeploymentConfigValues(testDto));
        task.put("testTargets", targets);
        updaterClient.submitTask(task);
        log.info("已受理部署配置诊断任务, targets={}", targets);
        return "配置诊断任务已受理";
    }

    @Override
    public String installHttpsCertificate(HttpsCertificateUploadDto uploadDto) {
        String currentVersion = installedProductVersion();
        requireConfigCapableUpdater();
        if (Objects.isNull(uploadDto)
                || Objects.isNull(uploadDto.getCertificate())
                || Objects.isNull(uploadDto.getPrivateKey())) {
            log.error("上传 HTTPS 证书失败, 文件不完整");
            throw new ServiceException("证书文件不完整");
        }
        if (StrUtil.isBlank(uploadDto.getHttpsPublicDomain()) || StrUtil.isBlank(uploadDto.getHttpsAdminDomain())) {
            log.error("上传 HTTPS 证书失败, 用户域名或管理域名为空");
            throw new ServiceException("请填写HTTPS域名");
        }
        if (uploadDto
                .getHttpsPublicDomain()
                .trim()
                .equalsIgnoreCase(uploadDto.getHttpsAdminDomain().trim())) {
            log.error("上传 HTTPS 证书失败, 用户域名与管理域名相同");
            throw new ServiceException("HTTPS域名不能相同");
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
        log.info("已受理 HTTPS 证书安装任务");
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
            log.error("一键升级被拒绝, 升级器协议版本过低, protocol={}", updater.getProtocolVersion());
            throw new ServiceException("请先升级升级器");
        }
        if (!updater.isReady()) {
            log.error("一键升级被拒绝, 升级器状态={}", updater.getStatus());
            throw new ServiceException("升级器不可用");
        }
        ManifestSnapshot snapshot = loadManifestSnapshot(true);
        UpgradeManifest manifest = snapshot.manifest;
        if (manifest == null || StrUtil.isBlank(manifest.getProductVersion())) {
            log.error("一键升级被拒绝, 更新清单不可用, error={}", snapshot.error);
            throw new ServiceException("更新源不可用");
        }
        if (!VersionCompareUtil.isNewer(manifest.getProductVersion(), currentVersion)) {
            log.info("一键升级被拒绝, 已是最新版本, current={}, remote={}", currentVersion, manifest.getProductVersion());
            throw new ServiceException("已是最新版本");
        }
        String latestUpdaterVersion = manifest.getUpdater() == null
                ? null
                : StrUtil.trimToNull(manifest.getUpdater().getVersion());
        boolean updaterVersionBehind = StrUtil.isNotBlank(latestUpdaterVersion)
                && StrUtil.isNotBlank(updater.getVersion())
                && VersionCompareUtil.isNewer(latestUpdaterVersion, updater.getVersion());
        if (updaterVersionBehind || Objects.equals(updater.getStatus(), UpdaterClient.STATUS_INCOMPATIBLE)) {
            log.error(
                    "系统升级被拒绝, 必须先升级升级器, localUpdater={}, latestUpdater={}, status={}",
                    updater.getVersion(),
                    latestUpdaterVersion,
                    updater.getStatus());
            throw new ServiceException("请先升级升级器");
        }
        String minimumVersion = StrUtil.trimToNull(manifest.getMinimumVersion());
        if (StrUtil.isNotBlank(minimumVersion) && VersionCompareUtil.isNewer(minimumVersion, currentVersion)) {
            log.error(
                    "一键升级被拒绝, 当前版本低于允许直升的最低版本, current={}, minimum={}, target={}",
                    currentVersion,
                    minimumVersion,
                    manifest.getProductVersion());
            throw new ServiceException("版本过低需逐级升级");
        }
        JSONObject task = buildTask("UPGRADE", currentVersion, manifest.getProductVersion());
        task.put("manifestUrl", snapshot.sourceUrl);
        task.put("buildFromSource", true);
        updaterClient.submitTask(task);
        log.info("已受理一键升级任务, current={}, target={}", currentVersion, manifest.getProductVersion());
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
            log.error("升级器在线升级被拒绝, 升级器状态={}", updater.getStatus());
            throw new ServiceException("升级器不可用");
        }
        ManifestSnapshot snapshot = loadManifestSnapshot(true);
        UpgradeManifest manifest = snapshot.manifest;
        String latestUpdaterVersion = null;
        if (manifest != null && manifest.getUpdater() != null) {
            latestUpdaterVersion = StrUtil.trimToNull(manifest.getUpdater().getVersion());
        }
        if (StrUtil.isBlank(latestUpdaterVersion)) {
            log.error("升级器在线升级被拒绝, 更新清单未包含升级器版本, error={}", snapshot.error);
            throw new ServiceException("更新源不可用");
        }
        if (StrUtil.isBlank(updater.getVersion())
                || (!incompatible && !VersionCompareUtil.isNewer(latestUpdaterVersion, updater.getVersion()))) {
            log.info("升级器在线升级被拒绝, 已是最新版本, local={}, remote={}", updater.getVersion(), latestUpdaterVersion);
            throw new ServiceException("升级器已最新");
        }
        if (CollectionUtil.isEmpty(manifest.getUpdater().getPackages())) {
            log.error("升级器在线升级被拒绝, 清单未提供升级器制品集合");
            throw new ServiceException("升级包不可用");
        }
        JSONObject task = buildTask("UPDATER_UPGRADE", updater.getVersion(), latestUpdaterVersion);
        task.put("manifestUrl", snapshot.sourceUrl);
        task.put("downloadUrl", manifest.getUpdater().getDownloadUrl());
        updaterClient.submitTask(task);
        log.info("已受理升级器在线升级任务, local={}, target={}", updater.getVersion(), latestUpdaterVersion);
        return StrUtil.format("升级器升级任务已受理：{} → {}", updater.getVersion(), latestUpdaterVersion);
    }

    private String submitDeploymentConfigTask(String action, DeploymentConfigSaveDto saveDto) {
        String currentVersion = installedProductVersion();
        if (Objects.isNull(saveDto)) {
            log.error("提交部署配置任务失败, 参数为空");
            throw new ServiceException("参数不完整", HttpStatus.BAD_REQUEST);
        }
        JSONObject values = buildDeploymentConfigValues(saveDto);
        if ("CONFIG_APPLY".equals(action) && values.isEmpty()) {
            throw new ServiceException("请提交至少一项要应用的部署配置", HttpStatus.BAD_REQUEST);
        }
        requireConfigCapableUpdater();
        JSONObject task = buildTask(action, currentVersion, currentVersion);
        if (Objects.nonNull(saveDto.getConfigPath())) {
            task.put("configPath", saveDto.getConfigPath().trim());
        }
        task.put("configValues", values);
        updaterClient.submitTask(task);
        log.info("已受理部署配置任务, action={}, keys={}", action, values.keySet());
        return Objects.equals(action, "CONFIG_VALIDATE") ? "配置校验任务已受理" : "配置应用任务已受理";
    }

    private void requireConfigCapableUpdater() {
        UpdaterStatusVo updater = updaterClient.detect();
        if (!updater.isReady() || Objects.isNull(updater.getDeploymentConfig())) {
            log.error("部署配置任务被拒绝, 升级器状态={}, protocol={}", updater.getStatus(), updater.getProtocolVersion());
            throw new ServiceException("请先升级升级器");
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
            log.error("版本回退失败, 目标版本为空");
            throw new ServiceException("请选择回退版本");
        }
        UpdaterStatusVo updater = updaterClient.detect();
        if (!updater.isReady()) {
            log.error("版本回退被拒绝, 升级器状态={}", updater.getStatus());
            throw new ServiceException("升级器不可用");
        }
        if (StrUtil.isNotBlank(requestDto.getBackupId())) {
            String id = requestDto.getBackupId();
            if (!id.matches("[0-9]{14}\\.[0-9]{9}-(upgrade|rollback)-[A-Za-z0-9._-]+")) {
                throw new ServiceException("本机备份编号无效");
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
            log.error("版本回退被拒绝, 目标版本不在清单中, target={}", requestDto.getTargetVersion());
            throw new ServiceException("回退版本不可用");
        }
        if (!VersionCompareUtil.isNewer(currentVersion, release.getVersion())) {
            log.error("版本回退被拒绝, 目标版本不低于当前版本, current={}, target={}", currentVersion, release.getVersion());
            throw new ServiceException("回退版本不可用");
        }
        if (!Boolean.TRUE.equals(release.getDatabaseCompatible()) && StrUtil.isBlank(release.getDatabaseRollback())) {
            log.error("版本回退被拒绝, 数据库不兼容且无回退脚本, target={}", release.getVersion());
            throw new ServiceException("数据库不兼容");
        }
        if (!isHttpsUrl(StrUtil.trimToEmpty(release.getPackageUrl()))
                || StrUtil.isBlank(release.getSha256())
                || !release.getSha256().matches("(?i)^[0-9a-f]{64}$")) {
            log.error("版本回退被拒绝, 回退制品信息不完整, target={}", release.getVersion());
            throw new ServiceException("回退包不完整");
        }
        JSONObject task = buildTask("ROLLBACK", currentVersion, release.getVersion());
        task.put("manifestUrl", snapshot.sourceUrl);
        task.put("packageUrl", release.getPackageUrl());
        task.put("sha256", release.getSha256());
        task.put("databaseCompatible", release.getDatabaseCompatible());
        task.put("databaseRollback", release.getDatabaseRollback());
        task.put("backupRequired", true);
        updaterClient.submitTask(task);
        log.info("已受理版本回退任务, current={}, target={}", currentVersion, release.getVersion());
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
            throw new ServiceException("请填写备份目录和有效的保留份数");
        }
        if (!updaterClient.detect().isReady()
                || updaterClient.readVersionBackups().isEmpty()) {
            throw new ServiceException("升级器未就绪或未支持本机备份设置");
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
        String updaterDownloadUrl = StrUtil.trimToNull(upgradeConfig.get(UpgradeConfigKeys.KEY_UPDATER_DOWNLOAD_URL));
        vo.setUpdaterDownloadUrl(
                Objects.isNull(updaterDownloadUrl)
                        ? UpgradeConfigKeys.DEFAULT_UPDATER_DOWNLOAD_URL
                        : updaterDownloadUrl);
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
            log.error("保存升级源失败, 参数为空");
            throw new ServiceException("参数不完整");
        }
        String releaseChannel = StrUtil.trimToNull(saveDto.getReleaseChannel());
        if (Objects.nonNull(releaseChannel)
                && !Objects.equals(releaseChannel, UpgradeConfigKeys.CHANNEL_STABLE)
                && !Objects.equals(releaseChannel, UpgradeConfigKeys.CHANNEL_ALL)) {
            log.error("保存升级源失败, 渠道取值非法, releaseChannel={}", releaseChannel);
            throw new ServiceException("渠道取值错误");
        }
        int keepBackups = Objects.isNull(saveDto.getKeepBackups())
                ? UpgradeConfigKeys.DEFAULT_KEEP_BACKUPS
                : saveDto.getKeepBackups();
        if (keepBackups < UpgradeConfigKeys.MIN_KEEP_BACKUPS || keepBackups > UpgradeConfigKeys.MAX_KEEP_BACKUPS) {
            log.error("保存升级源失败, 备份保留份数越界, keepBackups={}", keepBackups);
            throw new ServiceException("备份份数需1-50");
        }
        if (Objects.nonNull(saveDto.getManifestUrl())) {
            String manifestUrl = saveDto.getManifestUrl().trim();
            if (StrUtil.isNotBlank(manifestUrl) && !isHttpsUrl(manifestUrl)) {
                log.error("保存升级源失败, 清单地址格式非法, manifestUrl={}", manifestUrl);
                throw new ServiceException("清单地址格式错误");
            }
            rightHandConfigService.upsertConfigValue(
                    UpgradeConfigKeys.CATEGORY_SYSTEM_UPGRADE, UpgradeConfigKeys.KEY_MANIFEST_URL, manifestUrl);
        }
        if (Objects.nonNull(saveDto.getUpdaterDownloadUrl())) {
            String updaterDownloadUrl = saveDto.getUpdaterDownloadUrl().trim();
            if (StrUtil.isNotBlank(updaterDownloadUrl) && !isHttpsUrl(updaterDownloadUrl)) {
                log.error("保存升级源失败, 下载地址格式非法, updaterDownloadUrl={}", updaterDownloadUrl);
                throw new ServiceException("下载地址格式错误");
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
            log.error("保存官方网关失败, 参数为空");
            throw new ServiceException("参数不完整");
        }
        boolean enabled = Boolean.TRUE.equals(saveDto.getEnabled());
        String baseUrl = StrUtil.trimToEmpty(saveDto.getBaseUrl());
        if (enabled && StrUtil.isBlank(baseUrl)) {
            log.error("保存官方网关失败, 启用时地址为空");
            throw new ServiceException("网关地址不能为空");
        }
        if (StrUtil.isNotBlank(baseUrl) && !isHttpUrl(baseUrl)) {
            log.error("保存官方网关失败, 地址格式非法, baseUrl={}", baseUrl);
            throw new ServiceException("地址格式错误");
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
            log.error("手动获取官方地址失败, error={}", snapshot.error);
            throw new ServiceException("更新源不可用");
        }
        return buildOfficialApiStatus(snapshot.manifest);
    }

    @Override
    public OfficialApiStatusVo applyOfficialApi() {
        OfficialApiStatusVo status = fetchOfficialApi();
        if (StrUtil.isBlank(status.getRemoteBaseUrl())) {
            log.error("应用官方地址失败, 更新清单未包含官方API地址");
            throw new ServiceException("暂无官方地址");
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
        String primaryUrl = resolveManifestUrl();
        ManifestSnapshot root = fetchManifestFrom(primaryUrl);
        if (root.transportFailure) {
            for (String mirrorUrl : officialMirrorUrls(primaryUrl)) {
                log.warn("官方更新源不可访问，尝试已签名清单镜像, primary={}, mirror={}", primaryUrl, mirrorUrl);
                root = fetchManifestFrom(mirrorUrl);
                if (!root.transportFailure) {
                    break;
                }
            }
        }
        if (Objects.isNull(root.manifest)) {
            return finishSnapshot(root);
        }
        UpgradeManifest selected = selectByReleaseChannel(root.manifest);
        return finishSnapshot(
                new ManifestSnapshot(selected, root.error, root.checkedAt, root.fetchedAtMs, root.sourceUrl, false));
    }

    static List<String> officialMirrorUrls(String manifestUrl) {
        if (Objects.equals(manifestUrl, UpgradeConfigKeys.DEFAULT_MANIFEST_URL)) {
            return List.of(OFFICIAL_GITHUB_MANIFEST_URL);
        }
        if (Objects.equals(manifestUrl, "https://gitee.com/gzxx-2025/aid-studio/raw/master/release/latest.json")) {
            return List.of(UpgradeConfigKeys.DEFAULT_MANIFEST_URL, OFFICIAL_GITHUB_MANIFEST_URL);
        }
        if (Objects.equals(manifestUrl, "https://gitee.com/gzxx-2025/aid-server/raw/master/release/latest.json")) {
            return List.of(UpgradeConfigKeys.DEFAULT_MANIFEST_URL, OFFICIAL_GITHUB_MANIFEST_URL);
        }
        return List.of();
    }

    static int fetchTimeoutMs(String manifestUrl) {
        return Objects.equals(manifestUrl, OFFICIAL_GITHUB_MANIFEST_URL)
                ? GITHUB_FALLBACK_TIMEOUT_MS
                : FETCH_TIMEOUT_MS;
    }

    private UpgradeManifest selectByReleaseChannel(UpgradeManifest root) {
        UpgradeManifest stable = toStableRelease(root);
        if (!Objects.equals(resolveReleaseChannel(), UpgradeConfigKeys.CHANNEL_ALL)) {
            return stable;
        }
        UpgradeManifest beta = toBetaRelease(root);
        if (Objects.isNull(beta) || StrUtil.isBlank(beta.getProductVersion())) {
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
            return new ManifestSnapshot(null, "更新地址未配置", checkedAt, now);
        }
        if (!isHttpsUrl(manifestUrl)) {
            log.error("更新地址格式非法, manifestUrl={}", manifestUrl);
            return new ManifestSnapshot(null, "更新地址格式错误", checkedAt, now);
        }
        try (HttpResponse response = HttpRequest.get(manifestUrl)
                .timeout(fetchTimeoutMs(manifestUrl))
                .setFollowRedirects(true)
                .header("Accept", "application/json")
                .execute()) {
            if (!response.isOk()) {
                log.error("更新源响应异常, url={}, status={}", manifestUrl, response.getStatus());
                return new ManifestSnapshot(
                        null, "更新源响应异常(" + response.getStatus() + ")", checkedAt, now, manifestUrl, true);
            }
            String body = response.body();
            if (StrUtil.isBlank(body) || body.length() > MAX_MANIFEST_BYTES) {
                log.error("更新清单内容非法, url={}, length={}", manifestUrl, body == null ? 0 : body.length());
                return new ManifestSnapshot(null, "更新清单内容非法", checkedAt, now);
            }
            if (!ManifestSignatureVerifier.verify(body, manifestPublicKey)) {
                log.error("更新清单签名校验失败, url={}", manifestUrl);
                return new ManifestSnapshot(null, "更新清单签名无效", checkedAt, now);
            }
            UpgradeManifest manifest = JSON.parseObject(body, UpgradeManifest.class);
            if (manifest == null || StrUtil.isBlank(manifest.getProductVersion())) {
                log.error("更新清单缺少版本号, url={}", manifestUrl);
                return new ManifestSnapshot(null, "更新清单缺少版本号", checkedAt, now);
            }
            return new ManifestSnapshot(manifest, null, checkedAt, now, manifestUrl, false);
        } catch (Exception e) {
            log.error("访问更新源失败, url={}", manifestUrl, e);
            return new ManifestSnapshot(null, "更新源访问失败", checkedAt, now, manifestUrl, true);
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
        return Objects.isNull(configured) || isLegacyOfficialManifestUrl(configured)
                ? UpgradeConfigKeys.DEFAULT_MANIFEST_URL
                : configured;
    }

    static boolean isLegacyOfficialManifestUrl(String url) {
        return Objects.equals(url, "https://gitee.com/gzxx-2025/aid-studio/raw/master/release/latest.json")
                || Objects.equals(url, "https://gitee.com/gzxx-2025/aid-server/raw/master/release/latest.json");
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
