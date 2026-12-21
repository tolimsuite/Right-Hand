package cn.tolim.righthand.application.core.modelhealth.service.impl;

import static cn.tolim.righthand.application.core.modelhealth.service.impl.ModelHealthRecorderImpl.BUCKET_MILLIS;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.modelhealth.dto.ModelHealthBoardRequest;
import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthQueryService;
import cn.tolim.righthand.application.core.modelhealth.vo.ModelHealthBoardVO;
import cn.tolim.righthand.application.core.modelhealth.vo.ModelHealthBucketVO;
import cn.tolim.righthand.application.core.modelhealth.vo.ModelHealthSummaryVO;
import cn.tolim.righthand.application.core.modelhealth.vo.ModelHealthTimelineVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandModelHealthStat;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandModelHealthStatService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.text.SimpleDateFormat;
import java.util.ArrayList;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelHealthQueryServiceImpl implements ModelHealthQueryService {

    private static final long WINDOW_MILLIS = 24L * 60 * 60 * 1000;
    private static final long DAY_MILLIS = 24L * 60 * 60 * 1000;
    private static final int WINDOW_7_DAYS = 7;
    private static final int WINDOW_15_DAYS = 15;
    private static final int WINDOW_30_DAYS = 30;
    private static final int BUCKET_COUNT = (int) (WINDOW_MILLIS / BUCKET_MILLIS);
    private static final String CACHE_KEY_PREFIX = "model_health:board:";
    private static final int CACHE_SECONDS = 60;
    private static final String ADMIN_OVERVIEW_CACHE_KEY = "model_health:admin_overview";
    private static final int ADMIN_OVERVIEW_CACHE_SECONDS = 30;
    private static final int ADMIN_OVERVIEW_MAX_LINES = 1000;
    private static final int DEFAULT_PAGE_SIZE = 20;
    private static final int MAX_PAGE_SIZE = 100;
    private static final String STATUS_NORMAL = "0";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_OPERATIONAL = "operational";
    private static final String STATUS_DEGRADED = "degraded";
    private static final String STATUS_ERROR = "error";
    private static final String STATUS_NONE = "none";

    private final IRightHandAiProviderService rightHandAiProviderService;
    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandModelHealthStatService modelHealthStatService;
    private final RedisCache redisCache;

    @Override
    public ModelHealthBoardVO queryBoard(ModelHealthBoardRequest request, boolean adminView) {
        ModelHealthBoardRequest query = Objects.isNull(request) ? new ModelHealthBoardRequest() : request;
        int pageNum = Objects.isNull(query.getPageNum()) || query.getPageNum() < 1 ? 1 : query.getPageNum();
        int pageSize = Objects.isNull(query.getPageSize()) || query.getPageSize() < 1
                ? DEFAULT_PAGE_SIZE
                : Math.min(query.getPageSize(), MAX_PAGE_SIZE);
        String providerCode = StrUtil.trimToEmpty(query.getProviderCode());
        String modelType = StrUtil.trimToEmpty(query.getModelType()).toLowerCase();

        String cacheKey = null;
        if (!adminView) {
            cacheKey = CACHE_KEY_PREFIX + providerCode + ":" + modelType + ":" + pageNum + ":" + pageSize;
            try {
                ModelHealthBoardVO cached = redisCache.getCacheObject(cacheKey);
                if (Objects.nonNull(cached)) {
                    return cached;
                }
            } catch (Exception e) {
                log.warn(Messages.get(
                        "log.application_core.modelhealth.service.impl.model_health_query_service_impl.1",
                        e.getMessage()));
            }
        }

        ModelHealthBoardVO board = buildBoard(providerCode, modelType, pageNum, pageSize, adminView);

        if (!adminView && Objects.nonNull(cacheKey)) {
            try {
                redisCache.setCacheObject(cacheKey, board, CACHE_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn(Messages.get(
                        "log.application_core.modelhealth.service.impl.model_health_query_service_impl.2",
                        e.getMessage()));
            }
        }
        return board;
    }

    @Override
    public ModelHealthBoardVO queryAdminOverview() {
        try {
            try {
                ModelHealthBoardVO cached = redisCache.getCacheObject(ADMIN_OVERVIEW_CACHE_KEY);
                if (Objects.nonNull(cached)) {
                    return cached;
                }
            } catch (Exception e) {
                log.warn(Messages.get(
                        "log.application_core.modelhealth.service.impl.model_health_query_service_impl.3",
                        e.getMessage()));
            }

            ModelHealthBoardVO board = buildBoard("", "", 1, ADMIN_OVERVIEW_MAX_LINES, true);
            try {
                redisCache.setCacheObject(
                        ADMIN_OVERVIEW_CACHE_KEY, board, ADMIN_OVERVIEW_CACHE_SECONDS, TimeUnit.SECONDS);
            } catch (Exception e) {
                log.warn(Messages.get(
                        "log.application_core.modelhealth.service.impl.model_health_query_service_impl.4",
                        e.getMessage()));
            }
            return board;
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.modelhealth.service.impl.model_health_query_service_impl.5", e.getMessage()));
            return null;
        }
    }

    private ModelHealthBoardVO buildBoard(
            String providerCode, String modelType, int pageNum, int pageSize, boolean adminView) {
        List<RightHandAiProvider> providers =
                rightHandAiProviderService.list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .select(
                                RightHandAiProvider::getId, RightHandAiProvider::getProviderCode,
                                RightHandAiProvider::getProviderName, RightHandAiProvider::getStatus)
                        .eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(!adminView, RightHandAiProvider::getStatus, STATUS_NORMAL)
                        .eq(StrUtil.isNotBlank(providerCode), RightHandAiProvider::getProviderCode, providerCode));
        Map<Long, RightHandAiProvider> providerById = new LinkedHashMap<>();
        for (RightHandAiProvider provider : providers) {
            providerById.put(provider.getId(), provider);
        }

        List<RightHandAiModel> models = CollectionUtil.isEmpty(providerById)
                ? new ArrayList<>()
                : rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(
                                RightHandAiModel::getId,
                                RightHandAiModel::getProviderId,
                                RightHandAiModel::getModelCode,
                                RightHandAiModel::getModelName,
                                RightHandAiModel::getModelType,
                                RightHandAiModel::getStatus,
                                RightHandAiModel::getPriority)
                        .eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(!adminView, RightHandAiModel::getStatus, STATUS_NORMAL)
                        .eq(StrUtil.isNotBlank(modelType), RightHandAiModel::getModelType, modelType)
                        .in(RightHandAiModel::getProviderId, providerById.keySet())
                        .orderByAsc(RightHandAiModel::getProviderId)
                        .orderByDesc(RightHandAiModel::getPriority)
                        .orderByAsc(RightHandAiModel::getId));

        long nowMillis = System.currentTimeMillis();
        Date windowStart = new Date(alignBucket(nowMillis) - WINDOW_MILLIS + BUCKET_MILLIS);
        List<RightHandModelHealthStat> stats =
                modelHealthStatService.list(Wrappers.<RightHandModelHealthStat>lambdaQuery()
                        .select(
                                RightHandModelHealthStat::getBucketTime, RightHandModelHealthStat::getModelCode,
                                RightHandModelHealthStat::getSuccessCount, RightHandModelHealthStat::getFailCount,
                                RightHandModelHealthStat::getTotalLatencyMs,
                                        RightHandModelHealthStat::getLastErrorMessage)
                        .ge(RightHandModelHealthStat::getBucketTime, windowStart));
        Map<String, Map<Long, RightHandModelHealthStat>> statByModel = new LinkedHashMap<>();
        for (RightHandModelHealthStat stat : stats) {
            statByModel
                    .computeIfAbsent(stat.getModelCode(), k -> new LinkedHashMap<>())
                    .put(stat.getBucketTime().getTime(), stat);
        }

        Map<String, long[]> agg7d = adminView ? aggregateSince(new Date(nowMillis - WINDOW_7_DAYS * DAY_MILLIS)) : null;
        Map<String, long[]> agg15d =
                adminView ? aggregateSince(new Date(nowMillis - WINDOW_15_DAYS * DAY_MILLIS)) : null;
        Map<String, long[]> agg30d =
                adminView ? aggregateSince(new Date(nowMillis - WINDOW_30_DAYS * DAY_MILLIS)) : null;

        List<ModelHealthTimelineVO> timelines = new ArrayList<>();
        for (RightHandAiModel model : models) {
            RightHandAiProvider provider = providerById.get(model.getProviderId());
            if (Objects.isNull(provider)) {
                continue;
            }
            ModelHealthTimelineVO timeline =
                    buildTimeline(model, provider, statByModel.get(model.getModelCode()), nowMillis, adminView);
            if (adminView) {
                fillMultiDayMetrics(timeline, agg7d, agg15d, agg30d);
            }
            timelines.add(timeline);
        }

        int operational = 0;
        int degraded = 0;
        int error = 0;
        int noData = 0;
        for (ModelHealthTimelineVO timeline : timelines) {
            if (STATUS_ERROR.equals(timeline.getLatestStatus())) {
                error++;
            } else if (STATUS_DEGRADED.equals(timeline.getLatestStatus())) {
                degraded++;
            } else if (STATUS_OPERATIONAL.equals(timeline.getLatestStatus())) {
                operational++;
            } else {
                noData++;
            }
        }

        int total = timelines.size();
        int fromIndex = Math.min((pageNum - 1) * pageSize, total);
        int toIndex = Math.min(fromIndex + pageSize, total);
        List<ModelHealthTimelineVO> page = new ArrayList<>(timelines.subList(fromIndex, toIndex));

        ModelHealthBoardVO board = new ModelHealthBoardVO();
        board.setTotal(total);
        board.setPageNum(pageNum);
        board.setPageSize(pageSize);
        board.setTrendPeriod("24h");
        board.setLastUpdated(new SimpleDateFormat("yyyy-MM-dd HH:mm:ss").format(new Date()));
        String overallStatus = error > 0
                ? STATUS_ERROR
                : (degraded > 0 ? STATUS_DEGRADED : (operational > 0 ? STATUS_OPERATIONAL : STATUS_NONE));
        board.setOverallStatus(overallStatus);
        board.setOverallStatusText(overallStatusText(overallStatus));
        board.setOperationalCount(operational);
        board.setDegradedCount(degraded);
        board.setErrorCount(error);
        board.setNoDataCount(noData);
        board.setProviderTimelines(page);
        return board;
    }

    private String overallStatusText(String overallStatus) {
        if (STATUS_ERROR.equals(overallStatus)) {
            return "部分服务异常";
        }
        if (STATUS_DEGRADED.equals(overallStatus)) {
            return "部分服务降级";
        }
        if (STATUS_NONE.equals(overallStatus)) {
            return "暂无调用数据";
        }
        return "所有服务运行正常";
    }

    private ModelHealthTimelineVO buildTimeline(
            RightHandAiModel model,
            RightHandAiProvider provider,
            Map<Long, RightHandModelHealthStat> bucketStats,
            long nowMillis,
            boolean adminView) {
        ModelHealthSummaryVO summary = buildSummary(bucketStats, nowMillis, adminView);

        ModelHealthTimelineVO timeline = new ModelHealthTimelineVO();
        timeline.setProviderId(provider.getId());
        timeline.setProviderCode(provider.getProviderCode());
        timeline.setProviderName(provider.getProviderName());
        timeline.setModelCode(model.getModelCode());
        timeline.setModelName(model.getModelName());
        timeline.setModelType(model.getModelType());
        timeline.setEnabled(Objects.equals(STATUS_NORMAL, model.getStatus()));
        timeline.setLatestStatus(summary.getLatestStatus());
        timeline.setTotalChecks(summary.getTotalChecks());
        timeline.setSuccessCount(summary.getSuccessCount());
        timeline.setFailCount(summary.getFailCount());
        timeline.setAvailabilityPct(summary.getAvailabilityPct());
        timeline.setAvgLatencyMs(summary.getAvgLatencyMs());
        timeline.setLatestLatencyMs(summary.getLatestLatencyMs());
        timeline.setItems(summary.getItems());
        return timeline;
    }

    private void fillMultiDayMetrics(
            ModelHealthTimelineVO timeline,
            Map<String, long[]> agg7d,
            Map<String, long[]> agg15d,
            Map<String, long[]> agg30d) {
        String modelCode = timeline.getModelCode();
        long[] sum7d = agg7d == null ? null : agg7d.get(modelCode);
        long[] sum15d = agg15d == null ? null : agg15d.get(modelCode);
        long[] sum30d = agg30d == null ? null : agg30d.get(modelCode);
        timeline.setAvailability7dPct(availabilityPct(sum7d));
        timeline.setAvailability15dPct(availabilityPct(sum15d));
        timeline.setAvailability30dPct(availabilityPct(sum30d));
        if (Objects.nonNull(sum7d) && sum7d[0] > 0) {
            timeline.setAvgLatency7dMs(sum7d[2] / sum7d[0]);
        }
    }

    private Double availabilityPct(long[] sums) {
        if (Objects.isNull(sums)) {
            return null;
        }
        long total = sums[0] + sums[1];
        if (total <= 0) {
            return null;
        }
        return Math.round(sums[0] * 10000.0 / total) / 100.0;
    }

    private Map<String, long[]> aggregateSince(Date since) {
        QueryWrapper<RightHandModelHealthStat> wrapper = new QueryWrapper<>();
        wrapper.select(
                        "model_code AS modelCode",
                        "COALESCE(SUM(success_count),0) AS successSum",
                        "COALESCE(SUM(fail_count),0) AS failSum",
                        "COALESCE(SUM(total_latency_ms),0) AS latencySum")
                .ge("bucket_time", since)
                .groupBy("model_code");
        Map<String, long[]> result = new LinkedHashMap<>();
        for (Map<String, Object> row : modelHealthStatService.listMaps(wrapper)) {
            String modelCode = Objects.isNull(row.get("modelCode")) ? null : String.valueOf(row.get("modelCode"));
            if (StrUtil.isBlank(modelCode)) {
                continue;
            }
            result.put(modelCode, new long[] {
                numberValue(row.get("successSum")), numberValue(row.get("failSum")), numberValue(row.get("latencySum"))
            });
        }
        return result;
    }

    private long numberValue(Object value) {
        return value instanceof Number ? ((Number) value).longValue() : 0L;
    }

    private ModelHealthSummaryVO buildSummary(
            Map<Long, RightHandModelHealthStat> bucketStats, long nowMillis, boolean adminView) {
        SimpleDateFormat timeFormat = new SimpleDateFormat("yyyy-MM-dd HH:mm:ss");
        long currentBucket = alignBucket(nowMillis);
        long firstBucket = currentBucket - (long) (BUCKET_COUNT - 1) * BUCKET_MILLIS;

        List<ModelHealthBucketVO> items = new ArrayList<>(BUCKET_COUNT);
        int totalSuccess = 0;
        int totalFail = 0;
        long totalLatency = 0;
        String latestStatus = null;
        Long latestLatency = null;
        for (int i = 0; i < BUCKET_COUNT; i++) {
            long bucketMillis = firstBucket + (long) i * BUCKET_MILLIS;
            RightHandModelHealthStat stat = bucketStats == null ? null : bucketStats.get(bucketMillis);
            ModelHealthBucketVO item = new ModelHealthBucketVO();
            item.setBucketTime(timeFormat.format(new Date(bucketMillis)));
            if (Objects.isNull(stat)) {
                item.setStatus(STATUS_NONE);
                item.setSuccessCount(0);
                item.setFailCount(0);
            } else {
                int success = stat.getSuccessCount() == null ? 0 : stat.getSuccessCount();
                int fail = stat.getFailCount() == null ? 0 : stat.getFailCount();
                long latency = stat.getTotalLatencyMs() == null ? 0 : stat.getTotalLatencyMs();
                item.setStatus(bucketStatus(success, fail));
                item.setSuccessCount(success);
                item.setFailCount(fail);
                if (success > 0) {
                    item.setAvgLatencyMs(latency / success);
                }
                if (adminView && fail > 0) {
                    item.setErrorMessage(stat.getLastErrorMessage());
                }
                totalSuccess += success;
                totalFail += fail;
                totalLatency += latency;
                if (success + fail > 0) {
                    latestStatus = item.getStatus();
                    if (Objects.nonNull(item.getAvgLatencyMs())) {
                        latestLatency = item.getAvgLatencyMs();
                    }
                }
            }
            items.add(item);
        }

        ModelHealthSummaryVO summary = new ModelHealthSummaryVO();
        summary.setLatestStatus(StrUtil.blankToDefault(latestStatus, STATUS_NONE));
        int totalChecks = totalSuccess + totalFail;
        summary.setTotalChecks(totalChecks);
        summary.setSuccessCount(totalSuccess);
        summary.setFailCount(totalFail);
        if (totalChecks > 0) {
            summary.setAvailabilityPct(Math.round(totalSuccess * 10000.0 / totalChecks) / 100.0);
        }
        if (totalSuccess > 0) {
            summary.setAvgLatencyMs(totalLatency / totalSuccess);
        }
        summary.setLatestLatencyMs(latestLatency);
        summary.setItems(items);
        return summary;
    }

    private String bucketStatus(int success, int fail) {
        if (fail <= 0) {
            return STATUS_OPERATIONAL;
        }
        return success > 0 ? STATUS_DEGRADED : STATUS_ERROR;
    }

    private long alignBucket(long millis) {
        return millis - (millis % BUCKET_MILLIS);
    }
}
