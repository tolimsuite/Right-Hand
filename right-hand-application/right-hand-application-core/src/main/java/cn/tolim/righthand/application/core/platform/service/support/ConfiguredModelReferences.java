package cn.tolim.righthand.application.core.platform.service.support;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiBusinessModelBindingMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelFuncConfigMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Component
@RequiredArgsConstructor
public class ConfiguredModelReferences implements ModelReferenceContributor {
    private final RightHandAiModelMapper models;
    private final RightHandAiModelFuncConfigMapper functions;
    private final RightHandAiBusinessModelBindingMapper bindings;
    private final RightHandAiModelAliasMapper aliases;

    @Override
    public List<DependencyReference> references(Set<Long> modelIds, Set<String> capabilityCodes) {
        List<DependencyReference> result = new ArrayList<>();
        Map<Long, RightHandAiModel> selected = models
                .selectList(current(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getId, RightHandAiModel::getModelCode)
                        .in(RightHandAiModel::getId, modelIds)))
                .stream()
                .collect(Collectors.toMap(RightHandAiModel::getId, Function.identity()));
        List<RightHandAiModelFuncConfig> pools =
                functions.selectList(current(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .select(
                                RightHandAiModelFuncConfig::getId, RightHandAiModelFuncConfig::getFuncCode,
                                RightHandAiModelFuncConfig::getFuncName, RightHandAiModelFuncConfig::getModelIds)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, "0")
                        .orderByAsc(RightHandAiModelFuncConfig::getId)));
        Map<String, RightHandAiModelFuncConfig> byCode = pools.stream()
                .collect(Collectors.toMap(
                        RightHandAiModelFuncConfig::getFuncCode, Function.identity(), (first, ignored) -> first));
        List<RightHandAiBusinessModelBinding> linked =
                bindings.selectList(current(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                        .select(
                                RightHandAiBusinessModelBinding::getId,
                                RightHandAiBusinessModelBinding::getModelId,
                                RightHandAiBusinessModelBinding::getFuncCode,
                                RightHandAiBusinessModelBinding::getCapabilityCode,
                                RightHandAiBusinessModelBinding::getDefaultCapability)
                        .in(RightHandAiBusinessModelBinding::getModelId, modelIds)
                        .in(
                                !capabilityCodes.isEmpty(),
                                RightHandAiBusinessModelBinding::getCapabilityCode,
                                capabilityCodes)
                        .orderByAsc(RightHandAiBusinessModelBinding::getId)));
        for (var link : linked) {
            var pool = byCode.get(link.getFuncCode());
            if (pool == null) continue;
            result.add(reference(
                    "MODEL_POOL",
                    pool.getId(),
                    pool.getFuncCode(),
                    pool.getFuncName(),
                    link.getModelId(),
                    link.getCapabilityCode(),
                    Boolean.TRUE.equals(link.getDefaultCapability()) ? "DEFAULT_CAPABILITY" : "ALLOWED_CAPABILITY",
                    "模型池仍绑定此能力"));
        }
        if (capabilityCodes.isEmpty()) {
            for (var pool : pools) {
                if (pool.getModelIds() == null || pool.getModelIds().isBlank()) continue;
                List<Long> ids;
                try {
                    ids = JSON.parseArray(pool.getModelIds(), Long.class);
                } catch (RuntimeException exception) {
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.platform.service.support.configured_model_references.1"),
                            409);
                }
                if (ids == null)
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.platform.service.support.configured_model_references.1"),
                            409);
                for (Long id : ids.stream().distinct().toList()) {
                    if (!selected.containsKey(id)
                            || linked.stream()
                                    .anyMatch(link -> id.equals(link.getModelId())
                                            && pool.getFuncCode().equals(link.getFuncCode()))) continue;
                    result.add(reference(
                            "MODEL_POOL",
                            pool.getId(),
                            pool.getFuncCode(),
                            pool.getFuncName(),
                            id,
                            null,
                            "ALLOWED_MODEL",
                            "模型池仍保留此模型"));
                }
            }
        }
        for (var alias : aliases.selectList(current(Wrappers.<RightHandAiModelAlias>lambdaQuery()
                .select(
                        RightHandAiModelAlias::getId,
                        RightHandAiModelAlias::getLegacyModelCode,
                        RightHandAiModelAlias::getModelId,
                        RightHandAiModelAlias::getCapabilityCode,
                        RightHandAiModelAlias::getBindingCode)
                .in(RightHandAiModelAlias::getModelId, modelIds)
                .in(!capabilityCodes.isEmpty(), RightHandAiModelAlias::getCapabilityCode, capabilityCodes)
                .orderByAsc(RightHandAiModelAlias::getId)))) {
            result.add(reference(
                    "MODEL_ALIAS",
                    alias.getId(),
                    alias.getLegacyModelCode(),
                    alias.getLegacyModelCode(),
                    alias.getModelId(),
                    alias.getCapabilityCode(),
                    "COMPATIBILITY_ROUTE",
                    "旧模型标识仍映射到此能力"));
        }
        return result;
    }

    public static DependencyReference reference(
            String type,
            Long id,
            String code,
            String name,
            Long modelId,
            String capabilityCode,
            String purpose,
            String reason) {
        DependencyReference reference = new DependencyReference();
        reference.setType(type);
        reference.setId(String.valueOf(id));
        reference.setCode(code);
        reference.setName(name);
        reference.setModelId(modelId == null ? null : String.valueOf(modelId));
        reference.setCapabilityCode(capabilityCode);
        reference.setPurpose(purpose);
        reference.setReason(reason);
        return reference;
    }

    public static <T> LambdaQueryWrapper<T> current(LambdaQueryWrapper<T> query) {
        // PostgreSQL uses FOR SHARE; callers must not combine this with COUNT(*) aggregates.
        return TransactionSynchronizationManager.isActualTransactionActive() ? query.last("FOR SHARE") : query;
    }
}
