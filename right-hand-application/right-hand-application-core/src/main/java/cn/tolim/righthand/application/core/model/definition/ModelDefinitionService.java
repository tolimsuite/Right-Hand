package cn.tolim.righthand.application.core.model.definition;

import cn.hutool.core.bean.BeanUtil;
import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelAlias;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelAliasMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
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
public class ModelDefinitionService {
    private final IRightHandAiModelService models;
    private final RightHandAiModelAliasMapper aliases;
    private final ModelBusinessBindingService businessBindings;
    private final IRightHandAiProviderService providers;
    private final ObjectMapper objectMapper;
    private final HeartModelRouteService heartModelRoutes;
    private final ModelCapabilityOverrideService capabilityOverrides;

    public void preload(List<RightHandAiModel> models) {
        if (models == null || models.isEmpty()) return;
        preloadForManagement(models);
        var ids = models.stream().map(RightHandAiModel::getId).toList();
        var old = aliases.selectList(
                Wrappers.<RightHandAiModelAlias>lambdaQuery().in(RightHandAiModelAlias::getModelId, ids));
        var aliasesByModel =
                old.stream().collect(java.util.stream.Collectors.groupingBy(RightHandAiModelAlias::getModelId));
        for (var model : models) {
            model.setLegacyAliases(aliasesByModel.getOrDefault(model.getId(), List.of()));
        }
    }

    void preloadForManagement(List<RightHandAiModel> models) {
        if (models == null || models.isEmpty()) return;
        var definitionsByModel = definitionsForModels(models);
        for (var model : models) {
            var configured = definitionsByModel.getOrDefault(model.getId(), List.of());
            model.setStructuredCapabilities(!configured.isEmpty());
            model.setCapabilities(configured);
            if (!configured.isEmpty()) ModelSupportOverview.apply(model, configured);
        }
    }

    public List<ModelCapabilityDefinition> definitions(Long modelId) {
        return modelId == null ? List.of() : definitionsByIds(List.of(modelId)).getOrDefault(modelId, List.of());
    }

    public Map<Long, List<ModelCapabilityDefinition>> definitionsByIds(List<Long> ids) {
        if (ids == null || ids.isEmpty()) return Map.of();
        List<RightHandAiModel> rows = models.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(RightHandAiModel::getId, RightHandAiModel::getHeartRouteKey)
                .in(RightHandAiModel::getId, ids));
        return definitionsForModels(rows);
    }

    public Set<Long> structuredModelIds(List<Long> modelIds) {
        if (modelIds == null || modelIds.isEmpty()) return Set.of();
        return definitionsByIds(modelIds).entrySet().stream()
                .filter(entry -> !entry.getValue().isEmpty())
                .map(Map.Entry::getKey)
                .collect(java.util.stream.Collectors.toSet());
    }

    private Map<Long, List<ModelCapabilityDefinition>> definitionsForModels(Collection<RightHandAiModel> rows) {
        List<String> routeKeys = rows.stream()
                .map(RightHandAiModel::getHeartRouteKey)
                .filter(key -> key != null && !key.isBlank())
                .toList();
        if (routeKeys.isEmpty()) return Map.of();
        Map<String, List<ModelCapabilityDefinition>> definitionsByRoute =
                heartModelRoutes.definitionsByRouteKey(routeKeys);
        Map<Long, List<ModelCapabilityDefinition>> result = new LinkedHashMap<>();
        for (RightHandAiModel row : rows) {
            List<ModelCapabilityDefinition> definitions =
                    definitionsByRoute.getOrDefault(normalizeKey(row.getHeartRouteKey()), List.of());
            if (!definitions.isEmpty()) result.put(row.getId(), definitions);
        }
        return result;
    }

    public RightHandAiModelAlias alias(String code) {
        if (code == null || code.isBlank()) return null;
        RightHandAiModelAlias alias = aliases.selectOne(
                Wrappers.<RightHandAiModelAlias>lambdaQuery().eq(RightHandAiModelAlias::getLegacyModelCode, code));
        if (alias == null || !Objects.equals(alias.getLegacyModelCode(), code)) return null;
        RightHandAiModel active = models
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(RightHandAiModel::getId)
                        .eq(RightHandAiModel::getModelCode, code)
                        .eq(RightHandAiModel::getDelFlag, "0")
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return active != null && !Objects.equals(active.getId(), alias.getModelId()) ? null : alias;
    }

    public RightHandAiModelAlias alias(Long id) {
        if (id == null) return null;
        return aliases.selectOne(
                Wrappers.<RightHandAiModelAlias>lambdaQuery().eq(RightHandAiModelAlias::getLegacyModelId, id));
    }

    public List<RightHandAiModelAlias> aliasesForModel(Long id) {
        if (id == null) return List.of();
        return aliases.selectList(
                Wrappers.<RightHandAiModelAlias>lambdaQuery().eq(RightHandAiModelAlias::getModelId, id));
    }

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.application.core.platform.service.support.ModelConnectionStore modelConnectionStore;

    public RightHandAiModel detail(Long id) {
        RightHandAiModelAlias old = alias(id);
        if (old != null) id = old.getModelId();
        RightHandAiModel model = models.selectRightHandAiModelById(id);
        if (model != null) {
            if (model.getDedicatedConnectionRevision() != null) {
                model.setDedicatedBaseUrl(modelConnectionStore.baseUrl(id, model.getDedicatedConnectionRevision()));
            }
            preloadForManagement(List.of(model));
            model.setBusinessBindings(businessBindings.forModel(id));
        }
        return model;
    }

    /**
     * Lists call protocols that the Heart registry actually declares for the given model type, plus any legacy
     * protocol still stored on RightHand models. Used by the admin model capability editor; never invents options.
     */
    public List<Map<String, String>> protocolOptions(String modelType) {
        String type = modelType == null ? "" : modelType.trim().toLowerCase(Locale.ROOT);
        if (!Set.of("image", "video", "text", "audio").contains(type)) return List.of();
        List<RightHandAiModel> rows = models.list(Wrappers.<RightHandAiModel>lambdaQuery()
                .select(RightHandAiModel::getId, RightHandAiModel::getHeartRouteKey, RightHandAiModel::getProtocol)
                .eq(RightHandAiModel::getModelType, type)
                .eq(RightHandAiModel::getDelFlag, "0"));
        Set<String> protocols = new java.util.TreeSet<>(String.CASE_INSENSITIVE_ORDER);
        for (RightHandAiModel row : rows) {
            if (row.getProtocol() != null && !row.getProtocol().isBlank()) {
                protocols.add(row.getProtocol().trim());
            }
        }
        List<String> routeKeys = rows.stream()
                .map(RightHandAiModel::getHeartRouteKey)
                .filter(key -> key != null && !key.isBlank())
                .distinct()
                .toList();
        Map<String, List<ModelCapabilityDefinition>> definitions = heartModelRoutes.definitionsByRouteKey(routeKeys);
        for (List<ModelCapabilityDefinition> list : definitions.values()) {
            for (ModelCapabilityDefinition definition : list) {
                if (definition.getBindings() == null) continue;
                for (ModelProtocolBinding binding : definition.getBindings()) {
                    if (binding.getProtocol() != null && !binding.getProtocol().isBlank()) {
                        protocols.add(binding.getProtocol().trim());
                    }
                }
            }
        }
        return protocols.stream().map(p -> Map.of("value", p, "label", p)).toList();
    }

    public boolean isUnchanged(RightHandAiModel request) {
        if (request.getDedicatedApiKey() != null
                && !request.getDedicatedApiKey().isBlank()) return false;
        return matchesEditableSnapshot(request, detail(request.getId()), objectMapper);
    }

    static boolean matchesEditableSnapshot(RightHandAiModel request, RightHandAiModel stored, ObjectMapper mapper) {
        if (stored == null
                || !Objects.equals(request.getId(), stored.getId())
                || !Objects.equals(request.getConfigVersion(), stored.getConfigVersion())) return false;
        JsonNode incoming = mapper.valueToTree(request);
        JsonNode baseline = mapper.valueToTree(stored);
        var fields = incoming.fields();
        while (fields.hasNext()) {
            var field = fields.next();
            if (field.getValue().isNull() || "updateBy".equals(field.getKey()) || "updateTime".equals(field.getKey()))
                continue;
            var previous = baseline.path(field.getKey());
            if ("billingMultiplier".equals(field.getKey()) || "costCredits".equals(field.getKey())) {
                var amount = "billingMultiplier".equals(field.getKey())
                        ? request.getBillingMultiplier()
                        : request.getCostCredits();
                var prior = "billingMultiplier".equals(field.getKey())
                        ? stored.getBillingMultiplier()
                        : stored.getCostCredits();
                if (prior == null || amount.compareTo(prior) != 0) return false;
            } else if (compareSnapshotValue(field.getValue(), previous) != 0) {
                return false;
            }
        }
        return true;
    }

    private static int compareSnapshotValue(JsonNode left, JsonNode right) {
        if (left.isNumber() && right.isNumber()) return left.decimalValue().compareTo(right.decimalValue());
        return left.equals(right) ? 0 : 1;
    }

    public RightHandAiModel project(RightHandAiModel model, String capabilityCode) {
        return project(model, capabilityCode, null);
    }

    public RightHandAiModel project(RightHandAiModel model, String capabilityCode, String businessDefaultsJson) {
        List<ModelCapabilityDefinition> configured =
                model.getCapabilities() == null ? definitions(model.getId()) : model.getCapabilities();
        List<ModelCapabilityDefinition> choices = ModelCapabilitySelection.candidates(configured, capabilityCode);
        if (choices.size() != 1) return null;
        String bindingCode = ModelBusinessBindingService.protocolBinding(businessDefaultsJson);
        List<ModelProtocolBinding> routes = choices.get(0).getBindings().stream()
                .filter(r -> Boolean.TRUE.equals(r.getEnabled())
                        && (bindingCode == null
                                ? Boolean.TRUE.equals(r.getDefaultBinding())
                                : bindingCode.equals(r.getCode())))
                .toList();
        if (routes.size() != 1) return null;
        ModelCapabilityDefinition definition;
        try {
            definition = ModelSchemaPresentation.withBusinessDefaults(
                    ModelEffectiveParameterConstraints.resolve(choices.get(0), routes.get(0)),
                    ModelBusinessBindingService.parameterDefaults(businessDefaultsJson));
        } catch (ServiceException incompatible) {
            return null;
        }
        var route = definition.getBindings().stream()
                .filter(item -> Objects.equals(item.getCode(), routes.get(0).getCode()))
                .findFirst()
                .orElseThrow();
        RightHandAiModel view = new RightHandAiModel();
        BeanUtil.copyProperties(model, view);
        view.setSelectedCapabilityCode(definition.getCode());
        view.setProtocol(route.getProtocol());
        view.setApiSuffix(route.getApiSuffix());
        view.setApiVersion(route.getApiVersion());
        view.setGenerateMode(definition.getGenerateMode());
        view.setCapabilityJson(JSON.toJSONString(route.getCapability()));
        view.setCapabilities(configured.stream()
                .map(item -> Objects.equals(item.getCode(), definition.getCode()) ? definition : item)
                .toList());
        ModelInvocationResolver.applyResolvedPresentation(view, definition, route);
        if (route.getBillingMode() != null) view.setBillingMode(route.getBillingMode());
        if (route.getBillingRule() != null) view.setBillingRuleJson(JSON.toJSONString(route.getBillingRule()));
        if (route.getCostCredits() != null) view.setCostCredits(route.getCostCredits());
        return view;
    }

    @Transactional(rollbackFor = Exception.class)
    public int save(RightHandAiModel model, boolean create) {
        RightHandAiModel current = create ? null : models.getById(model.getId());
        if (!create && (current == null || !"0".equals(current.getDelFlag()))) {
            fail(Messages.get("error.application_core.model.definition.model_definition_service.1"));
        }
        validateInvocationMode(model, current);
        List<ModelCapabilityDefinition> heartDefinitions = heartModelRoutes.definitionsFresh(model.getHeartRouteKey());
        if (heartDefinitions.isEmpty())
            fail(Messages.get("error.application_core.model.definition.model_definition_service.2"));
        ModelCapabilityOverrideService.PreparedOverride preparedOverride = null;
        if (model.getCapabilities() != null
                && !(create && model.getCapabilities().isEmpty())) {
            preparedOverride =
                    capabilityOverrides.prepare(model.getHeartRouteKey(), heartDefinitions, model.getCapabilities());
        }
        if (!create
                && (model.getProviderId() != null && !Objects.equals(model.getProviderId(), current.getProviderId())
                        || model.getModelCode() != null
                                && !Objects.equals(model.getModelCode(), current.getModelCode())))
            fail(Messages.get("error.application_core.model.definition.model_definition_service.3"));
        Long providerId = model.getProviderId() != null
                ? model.getProviderId()
                : current == null ? null : current.getProviderId();
        String identity = model.getRealModelCode() != null
                ? model.getRealModelCode().trim()
                : current == null ? null : current.getRealModelCode();
        if (model.getRealModelCode() != null) model.setRealModelCode(identity);
        if ((create || model.getRealModelCode() != null) && (identity == null || identity.isBlank()))
            fail(Messages.get("error.application_core.model.definition.model_definition_service.4"));
        if (create
                || current != null
                        && (!Objects.equals(current.getProviderId(), providerId)
                                || !Objects.equals(current.getRealModelCode(), identity))) {
            if (providers
                            .list(Wrappers.<RightHandAiProvider>lambdaQuery()
                                    .eq(RightHandAiProvider::getId, providerId)
                                    .last("FOR UPDATE"))
                            .stream()
                            .findFirst()
                            .orElse(null)
                    == null)
                fail(Messages.get("error.application_core.providerbalance.service.provider_balance_service.1"));
            if (models.count(Wrappers.<RightHandAiModel>lambdaQuery()
                            .eq(RightHandAiModel::getProviderId, providerId)
                            .eq(RightHandAiModel::getRealModelCode, identity)
                            .eq(RightHandAiModel::getDelFlag, "0")
                            .ne(model.getId() != null, RightHandAiModel::getId, model.getId()))
                    > 0) fail(Messages.get("error.application_core.model.definition.model_definition_service.5"));
        }
        if (create) {
            model.setDelFlag("0");
            if (model.getStatus() == null || model.getStatus().isBlank()) model.setStatus("0");
        }
        int changed = create ? models.insertRightHandAiModel(model) : models.updateRightHandAiModel(model);
        if (changed > 0) {
            if (preparedOverride != null) capabilityOverrides.store(preparedOverride);
            if (model.getBusinessBindings() != null)
                businessBindings.replaceForModel(
                        model.getId(), model.getBusinessBindings(), create ? model.getCreateBy() : model.getUpdateBy());
        }
        return changed;
    }

    public Map<String, Object> previewParameters(ModelCapabilityDefinition definition, Map<String, Object> parameters) {
        return ModelParameterValidator.preview(definition, parameters);
    }

    private void validateInvocationMode(RightHandAiModel model, RightHandAiModel current) {
        String routeKey = model.getHeartRouteKey() != null
                ? model.getHeartRouteKey().trim()
                : current == null ? null : current.getHeartRouteKey();
        if (routeKey == null || routeKey.isBlank())
            fail(Messages.get("error.application_core.model.definition.model_definition_service.7"));
        // Heart route keys are vendor:model_name; upstream model names may contain '/'.
        if (!routeKey.matches("[A-Za-z0-9][A-Za-z0-9._:/-]{0,127}"))
            fail(Messages.get("error.application_core.model.definition.model_definition_service.8"));
        model.setHeartRouteKey(routeKey);
        model.setInvocationMode(ModelInvocationModes.HEART);
    }

    private static String normalizeKey(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    private static void fail(String message) {
        log.info(Messages.get("log.application_core.model.definition.model_definition_service.2", message));
        throw new ServiceException(message);
    }
}
