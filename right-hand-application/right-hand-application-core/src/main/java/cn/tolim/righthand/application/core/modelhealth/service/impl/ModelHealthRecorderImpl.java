package cn.tolim.righthand.application.core.modelhealth.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.modelhealth.service.ModelHealthRecorder;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandModelHealthStat;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandModelHealthStatService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.ConcurrentHashMap;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelHealthRecorderImpl implements ModelHealthRecorder {

    public static final long BUCKET_MILLIS = 30L * 60 * 1000;

    private static final int ERROR_MAX_LEN = 200;

    private static final long PROVIDER_CACHE_TTL_MILLIS = 10L * 60 * 1000;

    private final IRightHandModelHealthStatService modelHealthStatService;
    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandAiProviderService rightHandAiProviderService;

    private final Map<String, ProviderCacheEntry> providerCache = new ConcurrentHashMap<>();

    @Override
    public void recordSuccess(String modelCode, String mediaType, Long latencyMs) {
        record(modelCode, mediaType, true, latencyMs, null);
    }

    @Override
    public void recordFailure(String modelCode, String mediaType, String errorMessage) {
        record(modelCode, mediaType, false, null, errorMessage);
    }

    private void record(String modelCode, String mediaType, boolean success, Long latencyMs, String errorMessage) {
        try {
            if (StrUtil.isBlank(modelCode)) {
                return;
            }
            Date bucketTime = alignBucket(System.currentTimeMillis());
            String providerCode = resolveProviderCode(modelCode);
            if (incrementBucket(bucketTime, modelCode, success, latencyMs, errorMessage) > 0) {
                return;
            }
            try {
                RightHandModelHealthStat stat = new RightHandModelHealthStat();
                stat.setBucketTime(bucketTime);
                stat.setProviderCode(StrUtil.nullToEmpty(providerCode));
                stat.setModelCode(modelCode);
                stat.setMediaType(mediaType);
                stat.setSuccessCount(success ? 1 : 0);
                stat.setFailCount(success ? 0 : 1);
                stat.setTotalLatencyMs(success && latencyMs != null && latencyMs > 0 ? latencyMs : 0L);
                if (!success) {
                    stat.setLastErrorMessage(cutError(errorMessage));
                    stat.setLastErrorTime(new Date());
                }
                stat.setCreateTime(new Date());
                stat.setUpdateTime(new Date());
                modelHealthStatService.save(stat);
            } catch (Exception dupEx) {
                incrementBucket(bucketTime, modelCode, success, latencyMs, errorMessage);
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.modelhealth.service.impl.model_health_recorder_impl.1",
                    modelCode,
                    success,
                    e.getMessage()));
        }
    }

    private int incrementBucket(
            Date bucketTime, String modelCode, boolean success, Long latencyMs, String errorMessage) {
        LambdaUpdateWrapper<RightHandModelHealthStat> wrapper = Wrappers.lambdaUpdate();
        wrapper.eq(RightHandModelHealthStat::getBucketTime, bucketTime);
        wrapper.eq(RightHandModelHealthStat::getModelCode, modelCode);
        if (success) {
            wrapper.setSql("success_count = success_count + 1");
            if (latencyMs != null && latencyMs > 0) {
                wrapper.setSql("total_latency_ms = total_latency_ms + " + latencyMs);
            }
        } else {
            wrapper.setSql("fail_count = fail_count + 1");
            wrapper.set(RightHandModelHealthStat::getLastErrorMessage, cutError(errorMessage));
            wrapper.set(RightHandModelHealthStat::getLastErrorTime, new Date());
        }
        wrapper.set(RightHandModelHealthStat::getUpdateTime, new Date());
        return modelHealthStatService.getBaseMapper().update(null, wrapper);
    }

    private Date alignBucket(long millis) {
        return new Date(millis - (millis % BUCKET_MILLIS));
    }

    private String cutError(String errorMessage) {
        return StrUtil.sub(StrUtil.nullToEmpty(errorMessage), 0, ERROR_MAX_LEN);
    }

    private String resolveProviderCode(String modelCode) {
        long now = System.currentTimeMillis();
        ProviderCacheEntry cached = providerCache.get(modelCode);
        if (Objects.nonNull(cached) && now < cached.expireAt) {
            return cached.providerCode;
        }
        String providerCode = "";
        try {
            RightHandAiModel model = rightHandAiModelService
                    .list(Wrappers.<RightHandAiModel>lambdaQuery()
                            .select(RightHandAiModel::getId, RightHandAiModel::getProviderId)
                            .eq(RightHandAiModel::getModelCode, modelCode)
                            .eq(RightHandAiModel::getDelFlag, "0")
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(model) && Objects.nonNull(model.getProviderId())) {
                RightHandAiProvider provider = rightHandAiProviderService
                        .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                                .select(RightHandAiProvider::getId, RightHandAiProvider::getProviderCode)
                                .eq(RightHandAiProvider::getId, model.getProviderId())
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (Objects.nonNull(provider)) {
                    providerCode = StrUtil.nullToEmpty(provider.getProviderCode());
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.modelhealth.service.impl.model_health_recorder_impl.2",
                    modelCode,
                    e.getMessage()));
        }
        providerCache.put(modelCode, new ProviderCacheEntry(providerCode, now + PROVIDER_CACHE_TTL_MILLIS));
        return providerCode;
    }

    private record ProviderCacheEntry(String providerCode, long expireAt) {}
}
