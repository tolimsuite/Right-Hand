package cn.tolim.righthand.application.core.platform.service.support;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelReferenceGuard {
    private static final int MAX_BATCH = 100;
    private static final int ERROR_REFERENCE_LIMIT = 100;
    private final RightHandAiModelMapper models;
    private final ObjectProvider<ModelReferenceContributor> contributors;

    public void lockModels(Collection<Long> modelIds) {
        Set<Long> ids = validateIds(modelIds);
        if (ids.isEmpty()) return;
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Model reference lock requires a transaction");
        List<RightHandAiModel> rows = models.selectList(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(RightHandAiModel::getId, RightHandAiModel::getDelFlag)
                .in(RightHandAiModel::getId, ids)
                .orderByAsc(RightHandAiModel::getId)
                .last("FOR UPDATE"));
        if (rows.size() != ids.size() || rows.stream().anyMatch(row -> !"0".equals(row.getDelFlag())))
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.13"), 400);
    }

    public void assertDeletable(Collection<Long> modelIds) {
        lockModels(modelIds);
        reject(page(modelIds, Set.of(), 0, ERROR_REFERENCE_LIMIT), "MODEL_IN_USE");
    }

    public void assertInvocationCurrent(Long modelId, Long expectedVersion) {
        validateIds(java.util.Collections.singletonList(modelId));
        if (!TransactionSynchronizationManager.isActualTransactionActive())
            throw new IllegalStateException("Model invocation check requires a transaction");
        List<RightHandAiModel> locked = models.selectList(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(
                        RightHandAiModel::getId,
                        RightHandAiModel::getConfigVersion,
                        RightHandAiModel::getStatus,
                        RightHandAiModel::getDelFlag)
                .eq(RightHandAiModel::getId, modelId)
                .last("FOR SHARE"));
        RightHandAiModel current = locked.isEmpty() ? null : locked.get(0);
        if (current == null || !"0".equals(current.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.model_reference_guard.1"), 400);
        long version = current.getConfigVersion() == null ? 0L : current.getConfigVersion();
        if (!"0".equals(current.getStatus()) || version != (expectedVersion == null ? 0L : expectedVersion)) {
            ApiErrorDetails detail = new ApiErrorDetails();
            detail.setErrorCode("MODEL_CONFIGURATION_CHANGED");
            detail.setField("modelName");
            detail.setReason(Messages.get("error.application_core.platform.service.support.model_reference_guard.7"));
            throw new ServiceException(
                            Messages.get("error.application_core.platform.service.support.model_reference_guard.2"),
                            409)
                    .setClientErrorData(detail);
        }
    }

    public void assertCapabilitiesRemovable(Long modelId, Set<String> capabilityCodes) {
        if (capabilityCodes == null || capabilityCodes.isEmpty()) return;
        lockModels(List.of(modelId));
        reject(page(List.of(modelId), capabilityCodes, 0, ERROR_REFERENCE_LIMIT), "CAPABILITY_IN_USE");
    }

    public ApiErrorDetails page(Collection<Long> modelIds, String capabilityCode, int page, int pageSize) {
        if (page < 1 || pageSize < 1 || pageSize > 100)
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.model_reference_guard.3"), 400);
        if (capabilityCode != null && !capabilityCode.matches("[a-z][a-z0-9_-]{0,95}"))
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.model_reference_guard.4"), 400);
        Set<Long> ids = validateIds(modelIds);
        if (!ids.isEmpty()
                && models.selectCount(Wrappers.<RightHandAiModel>lambdaQuery()
                                .in(RightHandAiModel::getId, ids)
                                .eq(RightHandAiModel::getDelFlag, "0"))
                        != ids.size())
            throw new ServiceException(
                    Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.13"), 400);
        return page(
                modelIds,
                capabilityCode == null || capabilityCode.isBlank() ? Set.of() : Set.of(capabilityCode),
                ((long) page - 1) * pageSize,
                pageSize);
    }

    private ApiErrorDetails page(Collection<Long> modelIds, Set<String> codes, long offset, int limit) {
        Set<Long> ids = validateIds(modelIds);
        long total = 0;
        long remainingOffset = offset;
        List<DependencyReference> items = new ArrayList<>();
        for (ModelReferenceContributor source : ids.isEmpty()
                ? List.<ModelReferenceContributor>of()
                : contributors.orderedStream().toList()) {
            var batch = source.page(ids, codes, remainingOffset, limit - items.size());
            total += batch.total();
            items.addAll(batch.items());
            remainingOffset = Math.max(0, remainingOffset - batch.total());
        }
        ApiErrorDetails result = new ApiErrorDetails();
        result.setTotalReferences(total);
        result.setReferences(items);
        return result;
    }

    private static void reject(ApiErrorDetails detail, String errorCode) {
        if (detail.getTotalReferences() == 0) return;
        detail.setErrorCode(errorCode);
        detail.setReason(Messages.get("error.application_core.platform.service.support.model_reference_guard.8"));
        detail.setRetryable(false);
        log.info(Messages.get(
                "log.application_core.platform.service.support.model_reference_guard.1",
                errorCode,
                detail.getTotalReferences()));
        throw new ServiceException(
                        Messages.get("error.application_core.orchestration.impl.ai_orchestration_service_impl.36"), 409)
                .setClientErrorData(detail);
    }

    private static Set<Long> validateIds(Collection<Long> modelIds) {
        if (modelIds == null)
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.model_reference_guard.5"), 400);
        if (modelIds.size() > MAX_BATCH || modelIds.stream().anyMatch(id -> id == null || id <= 0))
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.support.model_reference_guard.6"), 400);
        return new LinkedHashSet<>(modelIds.stream().sorted().toList());
    }
}
