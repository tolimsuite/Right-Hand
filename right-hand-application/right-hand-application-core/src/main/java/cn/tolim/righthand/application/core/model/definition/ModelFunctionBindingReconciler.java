package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.orchestration.dto.ModelPoolCapabilitySelection;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiBusinessModelBindingMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.ArrayList;
import java.util.Collections;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelFunctionBindingReconciler {
    private final RightHandAiBusinessModelBindingMapper bindings;
    private final IRightHandAiModelFuncConfigService functions;
    private final IRightHandAiModelService models;
    private final HeartModelRouteService heartModelRoutes;

    @Transactional(rollbackFor = Exception.class)
    public void reconcile(RightHandAiModelFuncConfig function, String actor) {
        reconcile(function, actor, Collections.emptyMap());
    }

    @Transactional(rollbackFor = Exception.class)
    public void reconcile(
            RightHandAiModelFuncConfig function,
            String actor,
            Map<Long, ModelPoolCapabilitySelection> requestedSelections) {
        List<Long> ids =
                function.getModelIds() == null ? List.of() : JSON.parseArray(function.getModelIds(), Long.class);
        List<RightHandAiBusinessModelBinding> previous =
                bindings.selectList(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                        .eq(RightHandAiBusinessModelBinding::getFuncCode, function.getFuncCode()));
        RightHandAiModelFuncConfig persisted = function.getId() == null ? null : functions.getById(function.getId());
        Set<Long> existingIds = persisted == null || persisted.getModelIds() == null
                ? Collections.emptySet()
                : new LinkedHashSet<>(JSON.parseArray(persisted.getModelIds(), Long.class));
        List<RightHandAiBusinessModelBinding> selected = new ArrayList<>();
        for (Long id : ids) {
            RightHandAiModel configuredModel = models.getById(id);
            List<ModelCapabilityDefinition> definitions = configuredModel == null
                            || configuredModel.getHeartRouteKey() == null
                            || configuredModel.getHeartRouteKey().isBlank()
                    ? List.of()
                    : heartModelRoutes.definitions(configuredModel.getHeartRouteKey());
            if (definitions.isEmpty()) continue;
            List<ModelCapabilityDefinition> candidates = definitions.stream()
                    .filter(d -> Boolean.TRUE.equals(d.getEnabled()))
                    .toList();
            if (candidates.isEmpty()) {
                fail(Messages.get(
                        "error.application_core.model.definition.model_function_binding_reconciler.1",
                        modelLabel(id),
                        poolLabel(function)));
            }

            List<RightHandAiBusinessModelBinding> rows;
            ModelPoolCapabilitySelection requested = requestedSelections == null ? null : requestedSelections.get(id);
            if (requested != null) {
                rows = requestedRows(id, requested, candidates, function);
            } else {
                List<RightHandAiBusinessModelBinding> source = function.getModelBindings() == null
                        ? (existingIds.contains(id) ? previous : List.of())
                        : function.getModelBindings();
                rows = source.stream()
                        .filter(row -> Objects.equals(row.getModelId(), id))
                        .toList();
                if (rows.isEmpty() && function.getModelBindings() == null) {
                    List<ModelCapabilityDefinition> defaults = candidates.stream()
                            .filter(d -> Boolean.TRUE.equals(d.getDefaultCapability()))
                            .toList();
                    if (candidates.size() == 1) {
                        rows = List.of(binding(id, candidates.get(0).getCode(), true));
                    } else if (defaults.size() == 1) {
                        rows = List.of(binding(id, defaults.get(0).getCode(), true));
                    }
                }
            }
            if (rows.isEmpty()
                    || rows.stream()
                                    .filter(row -> Boolean.TRUE.equals(row.getDefaultCapability()))
                                    .count()
                            != 1) {
                fail(Messages.get(
                        "error.application_core.model.definition.model_function_binding_reconciler.2",
                        modelLabel(id),
                        poolLabel(function)));
            }
            Set<String> codes = new LinkedHashSet<>();
            for (RightHandAiBusinessModelBinding row : rows) {
                ModelCapabilityDefinition definition = candidates.stream()
                        .filter(d -> Objects.equals(d.getCode(), row.getCapabilityCode()))
                        .findFirst()
                        .orElse(null);
                if (definition == null || !codes.add(row.getCapabilityCode())) {
                    fail(Messages.get(
                            "error.application_core.model.definition.model_function_binding_reconciler.3",
                            modelLabel(id),
                            poolLabel(function)));
                }
                RightHandAiBusinessModelBinding previousBinding = existingIds.contains(id)
                        ? previous.stream()
                                .filter(old -> Objects.equals(old.getModelId(), id)
                                        && Objects.equals(old.getCapabilityCode(), row.getCapabilityCode()))
                                .findFirst()
                                .orElse(null)
                        : null;
                if (StoryboardVideoPoolCapabilityPolicy.rejects(function.getFuncCode(), definition.getGenerateMode())
                        && previousBinding == null) {
                    fail(Messages.get("error.application_core.model.definition.model_business_binding_service.10"));
                }
                String retainedRoute = previousBinding == null
                        ? null
                        : ModelBusinessBindingService.protocolBinding(previousBinding.getDefaultsJson());
                String requestedRoute = ModelBusinessBindingService.protocolBinding(row.getDefaultsJson());
                if (requestedRoute != null && !Objects.equals(requestedRoute, retainedRoute)) {
                    fail(Messages.get("error.application_core.model.definition.model_function_binding_reconciler.4"));
                }
                String parameterDefaults = ModelBusinessBindingService.parameterDefaults(row.getDefaultsJson());
                if (parameterDefaults != null && !parameterDefaults.isBlank())
                    ModelParameterValidator.validateBusinessDefaults(definition, JSON.parseObject(parameterDefaults));
                RightHandAiBusinessModelBinding copy = new RightHandAiBusinessModelBinding();
                copy.setModelId(id);
                copy.setFuncCode(function.getFuncCode());
                copy.setCapabilityCode(row.getCapabilityCode());
                copy.setDefaultCapability(row.getDefaultCapability());
                copy.setDefaultsJson(
                        retainedRoute == null
                                ? parameterDefaults
                                : ModelBusinessBindingService.withProtocolBinding(parameterDefaults, retainedRoute));
                copy.setSortOrder(selected.size());
                copy.setCreateBy(actor);
                copy.setCreateTime(DateUtils.getNowDate());
                selected.add(copy);
            }
        }
        bindings.delete(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .eq(RightHandAiBusinessModelBinding::getFuncCode, function.getFuncCode()));
        selected.forEach(bindings::insert);
    }

    @Transactional(rollbackFor = Exception.class)
    public void removeForModels(String funcCode, List<Long> modelIds) {
        if (funcCode == null || modelIds == null || modelIds.isEmpty()) return;
        bindings.delete(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .eq(RightHandAiBusinessModelBinding::getFuncCode, funcCode)
                .in(RightHandAiBusinessModelBinding::getModelId, modelIds));
    }

    private List<RightHandAiBusinessModelBinding> requestedRows(
            Long modelId,
            ModelPoolCapabilitySelection requested,
            List<ModelCapabilityDefinition> candidates,
            RightHandAiModelFuncConfig function) {
        Set<String> allowed = candidates.stream()
                .map(ModelCapabilityDefinition::getCode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        Set<String> codes = requested.getCapabilityCodes() == null
                ? Collections.emptySet()
                : requested.getCapabilityCodes().stream()
                        .filter(Objects::nonNull)
                        .map(String::trim)
                        .filter(code -> !code.isBlank())
                        .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        String defaultCode = requested.getDefaultCapabilityCode() == null
                ? null
                : requested.getDefaultCapabilityCode().trim();
        if (codes.isEmpty() || defaultCode == null || defaultCode.isBlank() || !codes.contains(defaultCode)) {
            fail(Messages.get(
                    "error.application_core.model.definition.model_function_binding_reconciler.2",
                    modelLabel(modelId),
                    poolLabel(function)));
        }
        if (!allowed.containsAll(codes)) {
            fail(Messages.get(
                    "error.application_core.model.definition.model_function_binding_reconciler.1",
                    modelLabel(modelId),
                    poolLabel(function)));
        }
        if (candidates.stream()
                .anyMatch(d -> codes.contains(d.getCode())
                        && StoryboardVideoPoolCapabilityPolicy.rejects(function.getFuncCode(), d.getGenerateMode()))) {
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.10"));
        }
        return codes.stream()
                .map(code -> binding(modelId, code, Objects.equals(code, defaultCode)))
                .toList();
    }

    private RightHandAiBusinessModelBinding binding(Long modelId, String capabilityCode, boolean defaultCapability) {
        RightHandAiBusinessModelBinding row = new RightHandAiBusinessModelBinding();
        row.setModelId(modelId);
        row.setCapabilityCode(capabilityCode);
        row.setDefaultCapability(defaultCapability);
        return row;
    }

    private String modelLabel(Long modelId) {
        RightHandAiModel model = models.getById(modelId);
        if (model == null) return "#" + modelId;
        if (model.getModelName() != null && !model.getModelName().isBlank()) return model.getModelName();
        if (model.getModelCode() != null && !model.getModelCode().isBlank()) return model.getModelCode();
        return "#" + modelId;
    }

    private String poolLabel(RightHandAiModelFuncConfig function) {
        if (function.getFuncName() != null && !function.getFuncName().isBlank()) return function.getFuncName();
        return function.getFuncCode();
    }

    private static void fail(String message) {
        log.info(Messages.get("log.application_core.model.definition.model_business_binding_service.1", message));
        throw new ServiceException(message);
    }
}
