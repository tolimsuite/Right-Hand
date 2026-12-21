package cn.tolim.righthand.application.core.media.service;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class ConcurrencyConfigValidator {
    private static final String ERR_MODEL_OVER_PROVIDER = "并发超供应商上限";

    private static final String ERR_OVER_GLOBAL = "并发超全局上限";

    private static final String ERR_PROVIDER_UNDER_MODEL = "并发小于模型上限";

    private final MediaConcurrencyLimiter concurrencyLimiter;
    private final IRightHandAiModelService rightHandAiModelService;
    private final IRightHandAiProviderService rightHandAiProviderService;

    public void validateModelSave(RightHandAiModel model) {
        if (Objects.isNull(model)) {
            return;
        }
        int modelLimit = MediaConcurrencyLimiter.parseModelConcurrency(model.getScheduleStrategyJson());
        if (modelLimit == MediaConcurrencyLimiter.UNLIMITED) {
            return;
        }
        int globalLimit = concurrencyLimiter.getGlobalLimit();
        if (modelLimit > globalLimit) {
            log.error(Messages.get(
                    "log.application_core.media.service.concurrency_config_validator.1",
                    model.getModelCode(),
                    modelLimit,
                    globalLimit));
            throw new ServiceException(ERR_OVER_GLOBAL);
        }
        int providerLimit = resolveProviderLimit(model.getProviderId());
        if (providerLimit != MediaConcurrencyLimiter.UNLIMITED && modelLimit > providerLimit) {
            log.error(Messages.get(
                    "log.application_core.media.service.concurrency_config_validator.2",
                    model.getModelCode(),
                    model.getProviderId(),
                    modelLimit,
                    providerLimit));
            throw new ServiceException(ERR_MODEL_OVER_PROVIDER);
        }
    }

    public void validateProviderSave(RightHandAiProvider provider) {
        if (Objects.isNull(provider)) {
            return;
        }
        int providerLimit = MediaConcurrencyLimiter.parseProviderConcurrency(provider.getScheduleStrategyJson());
        if (providerLimit == MediaConcurrencyLimiter.UNLIMITED) {
            return;
        }
        int globalLimit = concurrencyLimiter.getGlobalLimit();
        if (providerLimit > globalLimit) {
            log.error(Messages.get(
                    "log.application_core.media.service.concurrency_config_validator.3",
                    provider.getId(),
                    providerLimit,
                    globalLimit));
            throw new ServiceException(ERR_OVER_GLOBAL);
        }
        if (Objects.isNull(provider.getId())) {
            return;
        }
        String conflictModelCode = findModelExceeding(provider.getId(), providerLimit);
        if (StrUtil.isNotBlank(conflictModelCode)) {
            log.error(Messages.get(
                    "log.application_core.media.service.concurrency_config_validator.4",
                    provider.getId(),
                    providerLimit,
                    conflictModelCode));
            throw new ServiceException(ERR_PROVIDER_UNDER_MODEL);
        }
    }

    private int resolveProviderLimit(Long providerId) {
        if (Objects.isNull(providerId)) {
            return MediaConcurrencyLimiter.UNLIMITED;
        }
        RightHandAiProvider provider = rightHandAiProviderService
                .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                        .select(RightHandAiProvider::getId, RightHandAiProvider::getScheduleStrategyJson)
                        .eq(RightHandAiProvider::getId, providerId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return Objects.isNull(provider)
                ? MediaConcurrencyLimiter.UNLIMITED
                : MediaConcurrencyLimiter.parseProviderConcurrency(provider.getScheduleStrategyJson());
    }

    private String findModelExceeding(Long providerId, int providerLimit) {
        List<RightHandAiModel> models = rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(RightHandAiModel::getModelCode, RightHandAiModel::getScheduleStrategyJson)
                .eq(RightHandAiModel::getProviderId, providerId));
        if (CollectionUtil.isEmpty(models)) {
            return null;
        }
        for (RightHandAiModel m : models) {
            int modelLimit = MediaConcurrencyLimiter.parseModelConcurrency(m.getScheduleStrategyJson());
            if (modelLimit != MediaConcurrencyLimiter.UNLIMITED && modelLimit > providerLimit) {
                return m.getModelCode();
            }
        }
        return null;
    }
}
