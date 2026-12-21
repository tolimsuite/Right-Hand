package cn.tolim.righthand.mgt.platform.monitor;

import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.service.MediaConcurrencyLimiter;
import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthQueryService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.relay.OfficialRelayService;
import cn.tolim.righthand.mgt.platform.monitor.vo.ModelQueueSnapshotVo;
import cn.tolim.righthand.mgt.platform.monitor.vo.ModelQueueStatVo;
import cn.tolim.righthand.mgt.platform.monitor.vo.ProviderQueueStatVo;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.Comparator;
import java.util.Date;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.atomic.AtomicBoolean;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelQueueMonitorService {
    private static final long SNAPSHOT_TTL_MS = 2000L;

    private static final long USAGE_TTL_MS = 60_000L;

    private static final int USAGE_WINDOW_HOURS = 24;

    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandAiProviderService rightHandAiProviderService;
    private final IRightHandExtractTaskService extractTaskService;
    private final IRightHandMediaTaskService mediaTaskService;
    private final MediaConcurrencyLimiter concurrencyLimiter;
    private final ModelHealthQueryService modelHealthQueryService;
    private final OfficialRelayService officialRelay;
    private volatile ModelQueueSnapshotVo cachedSnapshot;
    private volatile long snapshotCacheTime = 0L;
    private final AtomicBoolean refreshing = new AtomicBoolean(false);
    private volatile Map<String, Long> cachedUsage = Collections.emptyMap();
    private volatile long usageCacheTime = 0L;
    private final AtomicBoolean usageRefreshing = new AtomicBoolean(false);

    public ModelQueueSnapshotVo getSnapshot() {
        long now = System.currentTimeMillis();
        ModelQueueSnapshotVo snapshot = cachedSnapshot;
        if (snapshot != null && now - snapshotCacheTime < SNAPSHOT_TTL_MS) {
            return snapshot;
        }
        if (refreshing.compareAndSet(false, true)) {
            try {
                ModelQueueSnapshotVo fresh = buildSnapshot();
                cachedSnapshot = fresh;
                snapshotCacheTime = System.currentTimeMillis();
                return fresh;
            } catch (Exception e) {
                log.error(Messages.get("log.mgt.platform.monitor.model_queue_monitor_service.1"), e);
                return snapshot != null ? snapshot : emptySnapshot();
            } finally {
                refreshing.set(false);
            }
        }
        if (snapshot != null) {
            return snapshot;
        }
        for (int i = 0; i < 50 && cachedSnapshot == null; i++) {
            try {
                Thread.sleep(20L);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        return cachedSnapshot != null ? cachedSnapshot : emptySnapshot();
    }

    private ModelQueueSnapshotVo emptySnapshot() {
        ModelQueueSnapshotVo vo = new ModelQueueSnapshotVo();
        vo.setGeneratedAt(System.currentTimeMillis());
        vo.setModels(Collections.emptyList());
        vo.setProviders(Collections.emptyList());
        vo.setUsageWindowHours(USAGE_WINDOW_HOURS);
        return vo;
    }

    private ModelQueueSnapshotVo buildSnapshot() {
        long now = System.currentTimeMillis();

        List<RightHandAiModel> models = rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(
                        RightHandAiModel::getId,
                        RightHandAiModel::getProviderId,
                        RightHandAiModel::getModelCode,
                        RightHandAiModel::getRealModelCode,
                        RightHandAiModel::getModelName,
                        RightHandAiModel::getModelType,
                        RightHandAiModel::getGenerateMode,
                        RightHandAiModel::getStatus,
                        RightHandAiModel::getDelFlag,
                        RightHandAiModel::getProtocol,
                        RightHandAiModel::getApiSuffix,
                        RightHandAiModel::getScheduleStrategyJson)
                .eq(RightHandAiModel::getDelFlag, "0"));

        List<RightHandAiProvider> providers =
                rightHandAiProviderService.list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .select(
                                RightHandAiProvider::getId,
                                RightHandAiProvider::getProviderName,
                                RightHandAiProvider::getProviderCode,
                                RightHandAiProvider::getProviderCategory,
                                RightHandAiProvider::getDelFlag,
                                RightHandAiProvider::getBaseUrl,
                                RightHandAiProvider::getStatus,
                                RightHandAiProvider::getScheduleStrategyJson)
                        .eq(RightHandAiProvider::getDelFlag, "0"));
        Map<Long, RightHandAiProvider> providerMap = new HashMap<>();
        RightHandAiProvider relay = null;
        for (RightHandAiProvider p : providers) {
            providerMap.put(p.getId(), p);
            if (OfficialRelayService.CODE.equals(p.getProviderCode())) relay = p;
        }
        Long relayId = relay == null ? null : relay.getId();
        Set<Long> relayModels = officialRelay.activeMonitorModelIds(relay, models, providerMap);

        var queuedCounts = countQueuedMediaTaskByModel(relayId != null);
        Map<String, Integer> waitingByModel = queuedCounts.total();
        Map<Long, Integer> waitingByProvider = new HashMap<>();
        long totalWaiting =
                waitingByModel.values().stream().mapToLong(Integer::longValue).sum();
        long assignedWaiting = 0L;

        Map<String, Long> usageMap = getUsageMap();

        List<String> modelCodes = new ArrayList<>(models.size());
        for (RightHandAiModel m : models) {
            modelCodes.add(m.getModelCode());
        }
        Map<String, Integer> modelOccupied = concurrencyLimiter.getModelCountBatch(modelCodes);
        List<Long> providerIds = new ArrayList<>(providers.size());
        for (RightHandAiProvider p : providers) {
            providerIds.add(p.getId());
        }
        Map<Long, Integer> providerOccupied = concurrencyLimiter.getProviderCountBatch(providerIds);

        List<ModelQueueStatVo> modelRows = new ArrayList<>(models.size());
        Map<Long, Integer> providerModelCount = new HashMap<>();
        for (RightHandAiModel m : models) {
            ModelQueueStatVo row = new ModelQueueStatVo();
            row.setId(m.getId());
            row.setModelCode(m.getModelCode());
            row.setModelName(m.getModelName());
            row.setRealModelCode(m.getRealModelCode());
            row.setModelType(m.getModelType());
            row.setGenerateMode(m.getGenerateMode());
            row.setProviderId(m.getProviderId());
            boolean relayActive = relayModels.contains(m.getId());
            row.setOfficialRelayActive(relayActive);
            row.setStatus(m.getStatus());
            RightHandAiProvider p = m.getProviderId() == null ? null : providerMap.get(m.getProviderId());
            row.setProviderName(p != null ? p.getProviderName() : null);

            int limit = MediaConcurrencyLimiter.parseModelConcurrency(m.getScheduleStrategyJson());
            boolean limited = limit != MediaConcurrencyLimiter.UNLIMITED;
            row.setLimited(limited);
            row.setConcurrencyLimit(limited ? limit : null);

            long running = modelOccupied.getOrDefault(m.getModelCode(), 0);
            row.setRunning(running);
            long waiting = waitingByModel.getOrDefault(m.getModelCode(), 0);
            row.setWaiting(waiting);
            if (limited && limit > 0) {
                int pct = (int) Math.min(100L, Math.round(running * 100.0 / limit));
                row.setUsagePercent(pct);
                row.setSaturated(running >= limit);
            }
            row.setRecentUsage(usageMap.get(m.getModelCode()));

            modelRows.add(row);
            assignedWaiting += waiting;
            if (relayActive) {
                providerModelCount.merge(relayId, 1, Integer::sum);
            } else if (m.getProviderId() != null && !Objects.equals(relayId, m.getProviderId())) {
                providerModelCount.merge(m.getProviderId(), 1, Integer::sum);
            }
            int relayWaiting = queuedCounts.relay().getOrDefault(m.getModelCode(), 0);
            if (relayWaiting > 0) waitingByProvider.merge(relayId, relayWaiting, Integer::sum);
            if (m.getProviderId() != null) {
                waitingByProvider.merge(m.getProviderId(), (int) waiting - relayWaiting, Integer::sum);
            }
        }
        modelRows.sort(Comparator.comparing(ModelQueueStatVo::isSaturated)
                .reversed()
                .thenComparing(
                        Comparator.comparingLong(ModelQueueStatVo::getWaiting).reversed())
                .thenComparing(
                        Comparator.comparingLong(ModelQueueStatVo::getRunning).reversed()));

        List<ProviderQueueStatVo> providerRows = new ArrayList<>(providers.size());
        for (RightHandAiProvider p : providers) {
            ProviderQueueStatVo row = new ProviderQueueStatVo();
            row.setProviderId(p.getId());
            row.setProviderName(p.getProviderName());
            row.setProviderCode(p.getProviderCode());
            row.setStatus(p.getStatus());
            int limit = MediaConcurrencyLimiter.parseProviderConcurrency(p.getScheduleStrategyJson());
            boolean limited = limit != MediaConcurrencyLimiter.UNLIMITED;
            row.setLimited(limited);
            row.setConcurrencyLimit(limited ? limit : null);
            long running = providerOccupied.getOrDefault(p.getId(), 0);
            row.setRunning(running);
            long waiting = waitingByProvider.getOrDefault(p.getId(), 0);
            row.setWaiting(waiting);
            if (limited && limit > 0) {
                int pct = (int) Math.min(100L, Math.round(running * 100.0 / limit));
                row.setUsagePercent(pct);
                row.setSaturated(running >= limit);
            }
            row.setModelCount(providerModelCount.getOrDefault(p.getId(), 0));
            providerRows.add(row);
        }
        providerRows.sort(Comparator.comparing(ProviderQueueStatVo::isSaturated)
                .reversed()
                .thenComparing(Comparator.comparingLong(ProviderQueueStatVo::getWaiting)
                        .reversed())
                .thenComparing(Comparator.comparingLong(ProviderQueueStatVo::getRunning)
                        .reversed()));

        int globalLimit = concurrencyLimiter.getGlobalLimit();
        long globalRunning = concurrencyLimiter.getGlobalCount();

        ModelQueueSnapshotVo vo = new ModelQueueSnapshotVo();
        vo.setGeneratedAt(now);
        vo.setGlobalLimit(globalLimit);
        vo.setGlobalRunning(globalRunning);
        vo.setGlobalUsagePercent(
                globalLimit > 0 ? (int) Math.min(100L, Math.round(globalRunning * 100.0 / globalLimit)) : 0);
        vo.setTotalWaiting(totalWaiting);
        vo.setUnassignedProviderWaiting(Math.max(totalWaiting - assignedWaiting, 0L));
        vo.setUserDefaultLimit(concurrencyLimiter.getUserLimitValue());
        vo.setUsageWindowHours(USAGE_WINDOW_HOURS);
        vo.setModels(modelRows);
        vo.setProviders(providerRows);
        vo.setHealth(modelHealthQueryService.queryAdminOverview());
        return vo;
    }

    private QueuedModelCounts countQueuedMediaTaskByModel(boolean hasRelay) {
        Map<String, Integer> result = new HashMap<>();
        Map<String, Integer> relay = new HashMap<>();
        try {
            QueryWrapper<RightHandMediaTask> qw = new QueryWrapper<>();
            String relayCount = """
                    SUM(CASE WHEN pg_input_is_valid(provider_route_snapshot_json,'jsonb') THEN
                         CASE WHEN jsonb_typeof(provider_route_snapshot_json::jsonb -> 'officialRelayCredentialId')
                                   IN ('number','string') THEN 1 ELSE 0 END
                         ELSE 0 END) AS relayCnt
                    """;
            qw.select("model_name as modelName", "count(*) as cnt", hasRelay ? relayCount : "0 AS relayCnt");
            qw.eq("status", MediaTaskStatus.QUEUED.name());
            qw.isNotNull("model_name");
            qw.groupBy("model_name");
            List<Map<String, Object>> rows = mediaTaskService.getBaseMapper().selectMaps(qw);
            if (rows == null) {
                return new QueuedModelCounts(result, relay);
            }
            for (Map<String, Object> r : rows) {
                Object name = r.get("modelName");
                Object cnt = r.get("cnt");
                if (name == null) {
                    continue;
                }
                String modelCode = String.valueOf(name);
                result.put(modelCode, cnt instanceof Number count ? count.intValue() : 0);
                if (r.get("relayCnt") instanceof Number count && count.intValue() > 0) {
                    relay.put(modelCode, count.intValue());
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.mgt.platform.monitor.model_queue_monitor_service.2", e.getMessage()));
        }
        return new QueuedModelCounts(result, relay);
    }

    private record QueuedModelCounts(Map<String, Integer> total, Map<String, Integer> relay) {}

    private Map<String, Long> getUsageMap() {
        long now = System.currentTimeMillis();
        if (now - usageCacheTime < USAGE_TTL_MS) {
            return cachedUsage;
        }
        if (!usageRefreshing.compareAndSet(false, true)) {
            return cachedUsage;
        }
        try {
            Date windowStart = new Date(now - USAGE_WINDOW_HOURS * 3600_000L);
            QueryWrapper<RightHandExtractTask> qw = new QueryWrapper<>();
            qw.select("model_code as modelCode", "count(*) as cnt");
            qw.ge("create_time", windowStart);
            qw.eq("del_flag", "0");
            qw.isNotNull("model_code");
            qw.groupBy("model_code");
            List<Map<String, Object>> rows = extractTaskService.getBaseMapper().selectMaps(qw);
            Map<String, Long> usage = new HashMap<>();
            if (rows != null) {
                for (Map<String, Object> r : rows) {
                    Object code = r.get("modelCode");
                    Object cnt = r.get("cnt");
                    if (code == null) {
                        continue;
                    }
                    usage.put(String.valueOf(code), cnt == null ? 0L : Long.parseLong(String.valueOf(cnt)));
                }
            }
            cachedUsage = usage;
            usageCacheTime = System.currentTimeMillis();
        } catch (Exception e) {
            log.warn(Messages.get("log.mgt.platform.monitor.model_queue_monitor_service.3", e.getMessage()));
            usageCacheTime = System.currentTimeMillis();
        } finally {
            usageRefreshing.set(false);
        }
        return cachedUsage;
    }
}
