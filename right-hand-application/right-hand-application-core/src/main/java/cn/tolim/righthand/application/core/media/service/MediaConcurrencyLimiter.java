package cn.tolim.righthand.application.core.media.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.compose.config.MpsConfigManager;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.application.core.relay.OfficialRelayService;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class MediaConcurrencyLimiter {

    private static final String KEY_USER_PREFIX = "media:concurrent:user:";

    private static final String NONE_BUCKET = "none";

    private static final String FIELD_MAX_CONCURRENCY = "maxConcurrency";
    private static final String LEGACY_FIELD_MODEL_CONCURRENCY = "modelConcurrency";
    private static final String LEGACY_FIELD_PROVIDER_CONCURRENCY = "providerConcurrency";

    private static final String CONFIG_CATEGORY = "media";
    private static final String CONFIG_GLOBAL_LIMIT = "media_concurrent_limit_global";
    private static final String CONFIG_USER_LIMIT = "media_concurrent_limit_user";
    private static final String CONFIG_USER_LIMIT_PREFIX = "media_concurrent_limit_user_";
    private static final String CONFIG_RECONCILIATION_WAIT_MINUTES = "media_reconciliation_queue_wait_minutes";
    private static final String CONFIG_RECONCILIATION_ALLOWANCE = "media_reconciliation_permit_allowance";

    private static final long CONFIG_CACHE_TTL_SECONDS = 5L;

    private static final int DEFAULT_GLOBAL_LIMIT = 50;
    private static final int DEFAULT_USER_LIMIT = 5;
    private static final int DEFAULT_RECONCILIATION_WAIT_MINUTES = 30;
    private static final int DEFAULT_RECONCILIATION_ALLOWANCE = 5;

    public static final int UNLIMITED = Integer.MAX_VALUE;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private final MediaExecutionPermitService executionPermits;
    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;
    private final IRightHandConfigService rightHandConfigService;
    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandAiProviderService rightHandAiProviderService;
    private final MpsConfigManager mpsConfigManager;

    private volatile long configCacheTime = 0;
    private volatile int cachedGlobalLimit = DEFAULT_GLOBAL_LIMIT;
    private volatile int cachedUserLimit = DEFAULT_USER_LIMIT;
    private volatile int cachedReconciliationWaitMinutes = DEFAULT_RECONCILIATION_WAIT_MINUTES;
    private volatile int cachedReconciliationAllowance = DEFAULT_RECONCILIATION_ALLOWANCE;

    private final Map<Long, long[]> userLimitOverrideCache = new ConcurrentHashMap<>();

    private final Map<String, ModelMeta> modelMetaCache = new ConcurrentHashMap<>();

    private final Map<Long, long[]> providerLimitCache = new ConcurrentHashMap<>();

    private static final class ModelMeta {
        final int modelLimit;
        final Long providerId;
        final long expireAt;

        ModelMeta(int modelLimit, Long providerId, long expireAt) {
            this.modelLimit = modelLimit;
            this.providerId = providerId;
            this.expireAt = expireAt;
        }
    }

    public String reserve(Long taskId, Long userId, String modelCode) {
        return reserve(taskId, userId, modelCode, null);
    }

    public String reserve(RightHandMediaTask task) {
        return reserve(task.getId(), task.getUserId(), task.getModelName(), getRelayProviderId(task));
    }

    public String reserve(Long taskId, Long userId, String modelCode, Long relayProviderId) {
        int globalLimit = refreshConfig();
        ModelMeta meta = resolveModelMeta(modelCode);
        Long providerId = relayProviderId == null ? meta.providerId : relayProviderId;
        return executionPermits.reserve(
                taskId,
                userId,
                resolveUserKey(userId),
                StrUtil.blankToDefault(modelCode, NONE_BUCKET),
                providerId,
                new MediaExecutionPermitService.Limits(
                        globalLimit,
                        getUserLimitValue(userId),
                        meta.modelLimit,
                        resolveProviderLimit(providerId),
                        cachedReconciliationAllowance));
    }

    private volatile Long legacyRelayProviderId;

    public Long getRelayProviderId(RightHandMediaTask task) {
        String snapshot = task.getProviderRouteSnapshotJson();
        if (snapshot == null || !snapshot.contains("\"officialRelayCredentialId\"")) return null;
        try {
            var route = JSON.parseObject(snapshot);
            if (route == null || route.getLong("officialRelayCredentialId") == null) return null;
            Long providerId = route.getLong("officialRelayProviderId");
            if (providerId != null) return providerId;
            if (legacyRelayProviderId == null) {
                var relay = rightHandAiProviderService.getOne(
                        Wrappers.<RightHandAiProvider>lambdaQuery()
                                .select(RightHandAiProvider::getId)
                                .eq(RightHandAiProvider::getProviderCode, OfficialRelayService.CODE)
                                .eq(RightHandAiProvider::getDelFlag, "0"),
                        false);
                if (relay != null) legacyRelayProviderId = relay.getId();
            }
            return legacyRelayProviderId;
        } catch (JSONException invalid) {
            return null;
        }
    }

    public String getQueueWaitReason(RightHandMediaTask task) {
        return task == null ? null : getQueueWaitReason(java.util.List.of(task));
    }

    public boolean isReconciliationQueueWaitExpired(RightHandMediaTask task, long nowMillis) {
        refreshConfig();
        int waitMinutes = cachedReconciliationWaitMinutes;
        return waitMinutes > 0
                && task.getCreateTime() != null
                && nowMillis - task.getCreateTime().getTime() >= waitMinutes * 60_000L
                && MediaQueueWaitPolicy.UPSTREAM_RECONCILIATION.equals(getQueueWaitReason(task));
    }

    public String getQueueWaitReason(java.util.List<RightHandMediaTask> group) {
        if (group == null || group.isEmpty()) return null;
        var candidates = group.stream()
                .filter(t -> t != null
                        && t.getId() != null
                        && ("QUEUED".equals(t.getStatus()) || "PENDING".equals(t.getStatus())))
                .toList();
        if (candidates.isEmpty()) return null;
        RightHandMediaTask first = candidates.get(0);
        if (candidates.stream()
                .anyMatch(t -> !java.util.Objects.equals(t.getUserId(), first.getUserId())
                        || !java.util.Objects.equals(t.getModelName(), first.getModelName())))
            throw new IllegalArgumentException("MEDIA_WAIT_GROUP_IDENTITY_INVALID");
        ModelMeta meta = resolveModelMeta(first.getModelName());
        Long relayProviderId = getRelayProviderId(first);
        Long providerId = relayProviderId == null ? meta.providerId : relayProviderId;
        return executionPermits.queueWaitReason(
                candidates.stream().map(RightHandMediaTask::getId).toList(),
                resolveUserKey(first.getUserId()),
                StrUtil.blankToDefault(first.getModelName(), NONE_BUCKET),
                providerId,
                new MediaExecutionPermitService.Limits(
                        refreshConfig(),
                        getUserLimitValue(first.getUserId()),
                        meta.modelLimit,
                        resolveProviderLimit(providerId),
                        cachedReconciliationAllowance));
    }

    public String getCapacityWaitReason(RightHandMediaTask task) {
        if (task == null || task.getId() == null || !"QUEUED".equals(task.getStatus())) return null;
        ModelMeta meta = resolveModelMeta(task.getModelName());
        Long relayProviderId = getRelayProviderId(task);
        Long providerId = relayProviderId == null ? meta.providerId : relayProviderId;
        return executionPermits.capacityWaitReason(
                task.getId(),
                resolveUserKey(task.getUserId()),
                StrUtil.blankToDefault(task.getModelName(), NONE_BUCKET),
                providerId,
                new MediaExecutionPermitService.Limits(
                        refreshConfig(),
                        getUserLimitValue(task.getUserId()),
                        meta.modelLimit,
                        resolveProviderLimit(providerId),
                        cachedReconciliationAllowance));
    }

    public void activate(RightHandMediaTask task, Runnable closeTransport) {
        activate(task, "TEXT".equals(task.getMediaType()), closeTransport);
    }

    public void activate(RightHandMediaTask task, boolean synchronous, Runnable closeTransport) {
        executionPermits.activate(
                task.getExecutionPermitToken(),
                synchronous ? synchronousMode(task) : MediaExecutionPermitService.Mode.SUBMITTING,
                closeTransport);
    }

    private static MediaExecutionPermitService.Mode synchronousMode(RightHandMediaTask task) {
        return switch (task.getMediaType()) {
            case "TEXT" -> MediaExecutionPermitService.Mode.SYNC_TEXT;
            case "IMAGE" -> MediaExecutionPermitService.Mode.SYNC_IMAGE;
            case "AUDIO" -> MediaExecutionPermitService.Mode.SYNC_AUDIO;
            default -> throw new IllegalArgumentException("Unsupported synchronous media contract");
        };
    }

    public void requireOwned(RightHandMediaTask task) {
        executionPermits.requireOwned(task.getExecutionPermitToken());
    }

    public void release(RightHandMediaTask task) {
        if (task != null && task.getExecutionPermitToken() != null)
            executionPermits.release(
                    task.getExecutionPermitToken(), MediaExecutionPermitService.ReleaseReason.TASK_TERMINAL);
    }

    public void releaseToken(String token) {
        if (token != null) executionPermits.release(token, MediaExecutionPermitService.ReleaseReason.TASK_TERMINAL);
    }

    public void abortReservation(String token) {
        if (token != null)
            executionPermits.release(token, MediaExecutionPermitService.ReleaseReason.RESERVATION_ABORTED);
    }

    public void closeTextExecution(RightHandMediaTask task) {
        if (task != null && "TEXT".equals(task.getMediaType()) && task.getExecutionPermitToken() != null)
            executionPermits.release(
                    task.getExecutionPermitToken(),
                    MediaExecutionPermitService.ReleaseReason.LOCAL_TEXT_CONNECTION_CLOSED);
    }

    public void closeSynchronousExecution(RightHandMediaTask task) {
        if (task != null && task.getExecutionPermitToken() != null)
            executionPermits.finishLocalCall(task.getExecutionPermitToken());
    }

    public boolean releaseReturnedSynchronous(RightHandMediaTask task) {
        return executionPermits.releaseReturnedSynchronous(
                task.getExecutionPermitToken(), task.getId(), synchronousMode(task));
    }

    public Integer getQueuePosition(Long userId, Long taskId) {
        if (taskId == null) {
            return null;
        }
        RightHandMediaTask current = rightHandMediaTaskMapper.selectById(taskId);
        if (current == null || !MediaTaskStatus.QUEUED.name().equals(current.getStatus())) {
            return null;
        }
        return queuePosition(current, false);
    }

    public Integer getModelQueuePosition(RightHandMediaTask current) {
        if (current == null
                || !MediaTaskStatus.QUEUED.name().equals(current.getStatus())
                || current.getCreateTime() == null) return null;
        return queuePosition(current, true);
    }

    private Integer queuePosition(RightHandMediaTask current, boolean sameModel) {
        LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
        wrapper.eq(RightHandMediaTask::getStatus, MediaTaskStatus.QUEUED.name());
        if (sameModel) wrapper.eq(RightHandMediaTask::getModelName, current.getModelName());
        wrapper.and(w -> w.lt(RightHandMediaTask::getCreateTime, current.getCreateTime())
                .or()
                .nested(n -> n.eq(RightHandMediaTask::getCreateTime, current.getCreateTime())
                        .lt(RightHandMediaTask::getId, current.getId())));
        Long ahead = rightHandMediaTaskMapper.selectCount(wrapper);
        return ahead.intValue() + 1;
    }

    public int getGlobalCount() {
        return (int) Math.min(Integer.MAX_VALUE, executionPermits.count(null, null, null));
    }

    public int getUserCount(Long userId) {
        return userId == null
                ? 0
                : (int) Math.min(Integer.MAX_VALUE, executionPermits.count(resolveUserKey(userId), null, null));
    }

    public int getModelCount(String modelCode) {
        return StrUtil.isBlank(modelCode)
                ? 0
                : (int) Math.min(Integer.MAX_VALUE, executionPermits.count(null, modelCode, null));
    }

    public int getProviderCount(Long providerId) {
        return providerId == null
                ? 0
                : (int) Math.min(Integer.MAX_VALUE, executionPermits.count(null, null, providerId));
    }

    public Map<String, Integer> getModelCountBatch(List<String> modelCodes) {
        return executionPermits.countModels(modelCodes);
    }

    public Map<Long, Integer> getProviderCountBatch(List<Long> providerIds) {
        return executionPermits.countProviders(providerIds);
    }

    public int getGlobalLimit() {
        refreshConfig();
        return cachedGlobalLimit;
    }

    public int getUserLimitValue() {
        refreshConfig();
        return cachedUserLimit;
    }

    public int getUserLimitValue(Long userId) {
        refreshConfig();
        if (Objects.isNull(userId)) {
            return cachedUserLimit;
        }
        long now = System.currentTimeMillis();
        long[] cached = userLimitOverrideCache.get(userId);
        if (cached != null && cached[1] > now) {
            return cached[0] > 0 ? (int) cached[0] : cachedUserLimit;
        }
        int override = readConfigValue(CONFIG_USER_LIMIT_PREFIX + userId, -1);
        userLimitOverrideCache.put(userId, new long[] {override, now + CONFIG_CACHE_TTL_SECONDS * 1000L});
        return override > 0 ? override : cachedUserLimit;
    }

    public int getEffectiveConcurrencyLimit(Long userId, String modelCode) {
        return getEffectiveConcurrencyLimit(userId, modelCode, null);
    }

    public int getEffectiveConcurrencyLimit(Long userId, String modelCode, Long relayProviderId) {
        refreshConfig();
        ModelMeta meta = resolveModelMeta(modelCode);
        int effective = Math.min(cachedGlobalLimit, getUserLimitValue(userId));
        if (meta.modelLimit != UNLIMITED) {
            effective = Math.min(effective, meta.modelLimit);
        }
        int providerLimit = resolveProviderLimit(relayProviderId == null ? meta.providerId : relayProviderId);
        if (providerLimit != UNLIMITED) {
            effective = Math.min(effective, providerLimit);
        }
        return Math.max(1, effective);
    }

    private int refreshConfig() {
        long now = System.currentTimeMillis();
        if (now - configCacheTime < CONFIG_CACHE_TTL_SECONDS * 1000L) {
            return cachedGlobalLimit;
        }
        try {
            cachedGlobalLimit = readConfigValue(CONFIG_GLOBAL_LIMIT, DEFAULT_GLOBAL_LIMIT);
            cachedUserLimit = readConfigValue(CONFIG_USER_LIMIT, DEFAULT_USER_LIMIT);
            int waitMinutes = readConfigValue(CONFIG_RECONCILIATION_WAIT_MINUTES, DEFAULT_RECONCILIATION_WAIT_MINUTES);
            cachedReconciliationWaitMinutes =
                    waitMinutes >= 0 && waitMinutes <= 1440 ? waitMinutes : DEFAULT_RECONCILIATION_WAIT_MINUTES;
            int allowance = readConfigValue(CONFIG_RECONCILIATION_ALLOWANCE, DEFAULT_RECONCILIATION_ALLOWANCE);
            cachedReconciliationAllowance =
                    allowance >= 0 && allowance <= 20 ? allowance : DEFAULT_RECONCILIATION_ALLOWANCE;
            configCacheTime = now;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.media.service.media_concurrency_limiter.1"), e);
        }
        return cachedGlobalLimit;
    }

    private int readConfigValue(String configName, int defaultValue) {
        try {
            LambdaQueryWrapper<RightHandConfig> wrapper = new LambdaQueryWrapper<>();
            wrapper.eq(RightHandConfig::getCategory, CONFIG_CATEGORY);
            wrapper.eq(RightHandConfig::getConfigName, configName);
            wrapper.select(RightHandConfig::getConfigValue);
            wrapper.last("limit 1");
            RightHandConfig config = rightHandConfigService.getOne(wrapper);
            if (config != null && config.getConfigValue() != null) {
                return Integer.parseInt(config.getConfigValue().trim());
            }
        } catch (Exception ignored) {
        }
        return defaultValue;
    }

    private ModelMeta resolveModelMeta(String modelCode) {
        if (StrUtil.isBlank(modelCode)) {
            return new ModelMeta(UNLIMITED, null, 0L);
        }
        if (Set.of(
                        MpsConfigManager.MODE_TENCENT_MPS,
                        MpsConfigManager.MODE_ALIYUN_IMS,
                        MpsConfigManager.MODE_LOCAL_FFMPEG)
                .contains(modelCode)) {
            return new ModelMeta(
                    mpsConfigManager.getMaxConcurrency(modelCode),
                    null,
                    System.currentTimeMillis() + CONFIG_CACHE_TTL_SECONDS * 1000L);
        }
        long now = System.currentTimeMillis();
        ModelMeta cached = modelMetaCache.get(modelCode);
        if (cached != null && cached.expireAt > now) {
            return cached;
        }
        int limit = UNLIMITED;
        Long providerId = null;
        try {
            RightHandAiModel model = rightHandAiModelService.getOne(
                    Wrappers.<RightHandAiModel>lambdaQuery()
                            .select(
                                    RightHandAiModel::getModelCode,
                                    RightHandAiModel::getProviderId,
                                    RightHandAiModel::getScheduleStrategyJson)
                            .eq(RightHandAiModel::getModelCode, modelCode)
                            .last("LIMIT 1"),
                    false);
            if (model != null) {
                providerId = model.getProviderId();
                limit = parseModelConcurrency(model.getScheduleStrategyJson());
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.service.media_concurrency_limiter.2", modelCode, e.getMessage()));
        }
        ModelMeta meta = new ModelMeta(limit, providerId, now + CONFIG_CACHE_TTL_SECONDS * 1000L);
        modelMetaCache.put(modelCode, meta);
        return meta;
    }

    private int resolveProviderLimit(Long providerId) {
        if (Objects.isNull(providerId)) {
            return UNLIMITED;
        }
        long now = System.currentTimeMillis();
        long[] cached = providerLimitCache.get(providerId);
        if (cached != null && cached[1] > now) {
            return (int) cached[0];
        }
        int limit = UNLIMITED;
        try {
            RightHandAiProvider provider = rightHandAiProviderService.getOne(
                    Wrappers.<RightHandAiProvider>lambdaQuery()
                            .select(RightHandAiProvider::getId, RightHandAiProvider::getScheduleStrategyJson)
                            .eq(RightHandAiProvider::getId, providerId)
                            .last("LIMIT 1"),
                    false);
            if (provider != null) {
                limit = parseProviderConcurrency(provider.getScheduleStrategyJson());
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.service.media_concurrency_limiter.3", providerId, e.getMessage()));
        }
        providerLimitCache.put(providerId, new long[] {limit, now + CONFIG_CACHE_TTL_SECONDS * 1000L});
        return limit;
    }

    public static int parseMaxConcurrency(String scheduleStrategyJson) {
        return parseConcurrency(scheduleStrategyJson, null);
    }

    public static int parseModelConcurrency(String scheduleStrategyJson) {
        return parseConcurrency(scheduleStrategyJson, LEGACY_FIELD_MODEL_CONCURRENCY);
    }

    public static int parseProviderConcurrency(String scheduleStrategyJson) {
        return parseConcurrency(scheduleStrategyJson, LEGACY_FIELD_PROVIDER_CONCURRENCY);
    }

    private static int parseConcurrency(String scheduleStrategyJson, String legacyFieldName) {
        if (StrUtil.isBlank(scheduleStrategyJson)) {
            return UNLIMITED;
        }
        try {
            JsonNode node = OBJECT_MAPPER.readTree(scheduleStrategyJson);
            JsonNode field = node.get(FIELD_MAX_CONCURRENCY);
            if ((field == null || !field.isNumber()) && StrUtil.isNotBlank(legacyFieldName)) {
                field = node.get(legacyFieldName);
                if (field != null && field.isNumber()) {
                    log.warn(Messages.get(
                            "log.application_core.media.service.media_concurrency_limiter.4",
                            legacyFieldName,
                            FIELD_MAX_CONCURRENCY));
                }
            }
            if (field == null || !field.isNumber()) {
                return UNLIMITED;
            }
            int v = field.asInt();
            return v > 0 ? v : UNLIMITED;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.service.media_concurrency_limiter.5",
                    FIELD_MAX_CONCURRENCY,
                    e.getMessage()));
            return UNLIMITED;
        }
    }

    private String resolveUserKey(Long userId) {
        if (userId != null) {
            return KEY_USER_PREFIX + userId;
        }
        String ip = null;
        try {
            ip = cn.tolim.righthand.communal.utils.ip.IpUtils.getIpAddr();
        } catch (Throwable ignore) {
        }
        if (ip == null || ip.isEmpty() || "unknown".equalsIgnoreCase(ip)) {
            return KEY_USER_PREFIX + "anonymous";
        }
        String safeIp = ip.replace('.', '_').replace(':', '_');
        return KEY_USER_PREFIX + "anon:" + safeIp;
    }
}
