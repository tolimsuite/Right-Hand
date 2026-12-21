package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.orchestration.IAiOrchestrationService;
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
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelBusinessBindingService {
    private static final String PROTOCOL_BINDING = "_protocolBinding";

    public static String protocolBinding(String json) {
        var defaults = json == null || json.isBlank() ? null : JSON.parseObject(json);
        return defaults == null ? null : defaults.getString(PROTOCOL_BINDING);
    }

    static String withProtocolBinding(String json, String code) {
        var defaults = json == null || json.isBlank() ? new com.alibaba.fastjson2.JSONObject() : JSON.parseObject(json);
        defaults.put(PROTOCOL_BINDING, code);
        return defaults.toJSONString();
    }

    static String parameterDefaults(String json) {
        if (protocolBinding(json) == null) return json;
        var defaults = JSON.parseObject(json);
        defaults.remove(PROTOCOL_BINDING);
        return defaults.isEmpty() ? null : defaults.toJSONString();
    }

    private static final Set<String> INPUT_ADAPTIVE_IMAGE_FUNCTIONS = Set.of(
            "main_character_image", "main_scene_image", "main_prop_image", "main_storyboard_image", "image_edit");

    private final RightHandAiBusinessModelBindingMapper bindings;
    private final IRightHandAiModelService models;
    private final IRightHandAiModelFuncConfigService functions;
    private final IAiOrchestrationService orchestration;
    private final ModelFunctionBindingReconciler reconciler;
    private final HeartModelRouteService heartModelRoutes;

    public List<RightHandAiBusinessModelBinding> forModel(Long modelId) {
        return bindings.selectList(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .eq(RightHandAiBusinessModelBinding::getModelId, modelId)
                .orderByAsc(RightHandAiBusinessModelBinding::getSortOrder));
    }

    void removeMigratedModelBindings(Long retiredModelId) {
        bindings.delete(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .eq(RightHandAiBusinessModelBinding::getModelId, retiredModelId));
    }

    public List<RightHandAiBusinessModelBinding> forFunction(String funcCode) {
        return bindings.selectList(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .eq(RightHandAiBusinessModelBinding::getFuncCode, funcCode)
                .orderByAsc(RightHandAiBusinessModelBinding::getSortOrder));
    }

    @Transactional(rollbackFor = Exception.class)
    public int saveFunction(RightHandAiModelFuncConfig function, boolean creating, String actor) {
        if (!creating) {
            var current = functions
                    .list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                            .eq(RightHandAiModelFuncConfig::getId, function.getId())
                            .eq(RightHandAiModelFuncConfig::getDelFlag, "0")
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current == null)
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.1"));
            if (!Objects.equals(current.getFuncCode(), function.getFuncCode()))
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.2"));
        }
        orchestration.prepareFunctionUpdate(function, actor);
        reconciler.reconcile(function, actor);
        function.setUpdateBy(actor);
        return creating
                ? functions.insertRightHandAiModelFuncConfig(function)
                : functions.updateRightHandAiModelFuncConfig(function);
    }

    @Transactional(rollbackFor = Exception.class)
    public int deleteFunctions(Long[] ids) {
        if (ids == null || ids.length == 0) return 0;
        var selected = functions.list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                .in(RightHandAiModelFuncConfig::getId, List.of(ids))
                .eq(RightHandAiModelFuncConfig::getDelFlag, "0")
                .orderByAsc(RightHandAiModelFuncConfig::getId)
                .last("FOR UPDATE"));
        orchestration.validateFunctionConfigsRemovable(ids);
        int result = functions.deleteRightHandAiModelFuncConfigByIds(ids);
        if (result > 0 && !selected.isEmpty())
            bindings.delete(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                    .in(
                            RightHandAiBusinessModelBinding::getFuncCode,
                            selected.stream()
                                    .map(RightHandAiModelFuncConfig::getFuncCode)
                                    .toList()));
        return result;
    }

    public List<RightHandAiBusinessModelBinding> legacyBindings(RightHandAiModel model) {
        List<RightHandAiBusinessModelBinding> result = new ArrayList<>();
        List<ModelCapabilityDefinition> definitions = definitions(model);
        if (definitions.isEmpty()) return List.of();
        Set<String> availableCapabilities = definitions.stream()
                .filter(definition -> Boolean.TRUE.equals(definition.getEnabled()))
                .map(ModelCapabilityDefinition::getCode)
                .collect(java.util.stream.Collectors.toCollection(LinkedHashSet::new));
        for (RightHandAiModelFuncConfig function : functions.list(
                Wrappers.<RightHandAiModelFuncConfig>lambdaQuery().eq(RightHandAiModelFuncConfig::getDelFlag, "0"))) {
            if (function.getModelIds() == null
                    || !JSON.parseArray(function.getModelIds(), Long.class).contains(model.getId())) continue;
            String defaultCode =
                    businessCode(model.getModelCode(), definitions, function.getFuncCode(), function.getGenerateMode());
            if (INPUT_ADAPTIVE_IMAGE_FUNCTIONS.contains(function.getFuncCode())
                    && availableCapabilities.contains("text_to_image")
                    && availableCapabilities.contains("image_to_image")) {
                String adaptiveDefault =
                        Set.of("text_to_image", "image_to_image").contains(defaultCode)
                                ? defaultCode
                                : "image_edit".equals(function.getFuncCode()) ? "image_to_image" : "text_to_image";
                result.add(legacyBinding(
                        model.getId(),
                        function.getFuncCode(),
                        "text_to_image",
                        "text_to_image".equals(adaptiveDefault)));
                result.add(legacyBinding(
                        model.getId(),
                        function.getFuncCode(),
                        "image_to_image",
                        "image_to_image".equals(adaptiveDefault)));
            } else {
                result.add(legacyBinding(model.getId(), function.getFuncCode(), defaultCode, true));
            }
        }
        return result;
    }

    private RightHandAiBusinessModelBinding legacyBinding(
            Long modelId, String funcCode, String capabilityCode, boolean defaultCapability) {
        RightHandAiBusinessModelBinding row = new RightHandAiBusinessModelBinding();
        row.setModelId(modelId);
        row.setFuncCode(funcCode);
        row.setCapabilityCode(capabilityCode);
        row.setDefaultCapability(defaultCapability);
        return row;
    }

    public String capability(Long modelId, String funcCode, String requested) {
        RightHandAiModelFuncConfig function = functions.getOne(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                .eq(RightHandAiModelFuncConfig::getFuncCode, funcCode)
                .eq(RightHandAiModelFuncConfig::getDelFlag, "0")
                .eq(RightHandAiModelFuncConfig::getStatus, "0"));
        if (function == null
                || function.getModelIds() == null
                || !JSON.parseArray(function.getModelIds(), Long.class).contains(modelId))
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.3"));
        List<RightHandAiBusinessModelBinding> permitted = forFunction(funcCode).stream()
                .filter(b -> Objects.equals(b.getModelId(), modelId))
                .toList();
        if (permitted.isEmpty()) {
            RightHandAiModel model = models.getById(modelId);
            if (model == null) fail(Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
            List<ModelCapabilityDefinition> definitions = definitions(model);
            if (!definitions.isEmpty())
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.4"));
            if (requested != null && !requested.isBlank()) return requested;
            String fallback = function.getGenerateMode() == null
                    ? null
                    : function.getGenerateMode()
                            .trim()
                            .toLowerCase(java.util.Locale.ROOT)
                            .replace('-', '_');
            return fallback != null ? fallback : model.getGenerateMode();
        }
        if (requested != null && !requested.isBlank()) {
            if (permitted.stream().noneMatch(b -> requested.equals(b.getCapabilityCode())))
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.5"));
            return requireCompatibleCapability(modelId, funcCode, requested);
        }
        List<RightHandAiBusinessModelBinding> defaults = permitted.stream()
                .filter(b -> Boolean.TRUE.equals(b.getDefaultCapability()))
                .toList();
        if (defaults.size() != 1)
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.6"));
        return requireCompatibleCapability(modelId, funcCode, defaults.get(0).getCapabilityCode());
    }

    private String requireCompatibleCapability(Long modelId, String funcCode, String capabilityCode) {
        if (!"main_storyboard_video".equals(funcCode) && !"main_storyboard_video_multi_pro".equals(funcCode))
            return capabilityCode;
        ModelCapabilityDefinition definition = definitions(modelId).stream()
                .filter(item -> Objects.equals(item.getCode(), capabilityCode))
                .findFirst()
                .orElse(null);
        if (definition == null)
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.7"));
        if (StoryboardVideoPoolCapabilityPolicy.rejects(funcCode, definition.getGenerateMode())) {
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.8"));
        }
        return capabilityCode;
    }

    @Transactional(rollbackFor = Exception.class)
    public void replaceForModel(Long modelId, List<RightHandAiBusinessModelBinding> requested, String actor) {
        if (requested == null) return;
        RightHandAiModel model = models.getById(modelId);
        List<RightHandAiBusinessModelBinding> existing = forModel(modelId);
        if (sameBindings(existing, requested)) return;
        Set<String> functionCodes = new LinkedHashSet<>();
        existing.forEach(b -> functionCodes.add(b.getFuncCode()));
        legacyBindings(model).forEach(b -> functionCodes.add(b.getFuncCode()));
        Set<String> unique = new LinkedHashSet<>();
        List<ModelCapabilityDefinition> definitions = definitions(model);
        Set<String> allowed = new LinkedHashSet<>();
        for (ModelCapabilityDefinition definition : definitions) {
            if (Boolean.TRUE.equals(definition.getEnabled())) allowed.add(definition.getCode());
        }
        for (RightHandAiBusinessModelBinding binding : requested) {
            if (binding == null || binding.getFuncCode() == null || !allowed.contains(binding.getCapabilityCode()))
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.9"));
            ModelCapabilityDefinition chosen = definitions.stream()
                    .filter(item -> Objects.equals(item.getCode(), binding.getCapabilityCode()))
                    .findFirst()
                    .orElse(null);
            if (chosen != null
                    && StoryboardVideoPoolCapabilityPolicy.rejects(binding.getFuncCode(), chosen.getGenerateMode())) {
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.10"));
            }
            String route = protocolBinding(binding.getDefaultsJson());
            if (route != null
                    && (chosen == null
                            || chosen.getBindings() == null
                            || chosen.getBindings().stream()
                                    .noneMatch(item -> Boolean.TRUE.equals(item.getEnabled())
                                            && Objects.equals(item.getCode(), route))))
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.11"));
            if (!unique.add(binding.getFuncCode() + "/" + binding.getCapabilityCode()))
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.12"));
            functionCodes.add(binding.getFuncCode());
            String defaults = parameterDefaults(binding.getDefaultsJson());
            if (defaults != null && !defaults.isBlank()) {
                if (chosen == null)
                    fail(Messages.get("error.application_core.model.definition.model_business_binding_service.7"));
                ModelParameterValidator.validateBusinessDefaults(chosen, JSON.parseObject(defaults));
            }
        }
        for (String code : functionCodes.stream().sorted().toList()) {
            RightHandAiModelFuncConfig function = functions
                    .list(Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                            .eq(RightHandAiModelFuncConfig::getFuncCode, code)
                            .eq(RightHandAiModelFuncConfig::getDelFlag, "0")
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (function == null || !Objects.equals(function.getModelType(), model.getModelType()))
                fail(Messages.get("error.application_core.model.definition.business_model_resolver.1"));
            List<Long> ids = function.getModelIds() == null
                    ? new ArrayList<>()
                    : new ArrayList<>(JSON.parseArray(function.getModelIds(), Long.class));
            boolean selected = requested.stream().anyMatch(b -> code.equals(b.getFuncCode()));
            if (selected
                    && requested.stream()
                                    .filter(b -> code.equals(b.getFuncCode())
                                            && Boolean.TRUE.equals(b.getDefaultCapability()))
                                    .count()
                            != 1)
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.13"));
            boolean membershipChanged = selected ? !ids.contains(modelId) : ids.contains(modelId);
            if (selected && membershipChanged) ids.add(modelId);
            if (!selected && membershipChanged) ids.remove(modelId);
            if ("0".equals(function.getStatus()) && ids.isEmpty())
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.14"));
            if (!membershipChanged) continue;
            function.setModelIds(JSON.toJSONString(ids));
            orchestration.prepareFunctionUpdate(function, actor);
            function.setUpdateBy(actor);
            function.setUpdateTime(DateUtils.getNowDate());
            functions.updateById(function);
        }
        bindings.delete(Wrappers.<RightHandAiBusinessModelBinding>lambdaQuery()
                .eq(RightHandAiBusinessModelBinding::getModelId, modelId));
        int index = 0;
        for (RightHandAiBusinessModelBinding binding : requested) {
            RightHandAiBusinessModelBinding row = new RightHandAiBusinessModelBinding();
            row.setModelId(modelId);
            row.setFuncCode(binding.getFuncCode());
            row.setCapabilityCode(binding.getCapabilityCode());
            row.setDefaultCapability(binding.getDefaultCapability());
            row.setDefaultsJson(binding.getDefaultsJson());
            row.setSortOrder(index++);
            row.setCreateBy(actor);
            row.setCreateTime(DateUtils.getNowDate());
            bindings.insert(row);
        }
    }

    private static boolean sameBindings(
            List<RightHandAiBusinessModelBinding> existing, List<RightHandAiBusinessModelBinding> requested) {
        if (existing.size() != requested.size()) return false;
        for (int index = 0; index < existing.size(); index++) {
            RightHandAiBusinessModelBinding left = existing.get(index);
            RightHandAiBusinessModelBinding right = requested.get(index);
            if (right == null
                    || !Objects.equals(left.getFuncCode(), right.getFuncCode())
                    || !Objects.equals(left.getCapabilityCode(), right.getCapabilityCode())
                    || !Objects.equals(left.getDefaultCapability(), right.getDefaultCapability())
                    || !Objects.equals(left.getDefaultsJson(), right.getDefaultsJson())) return false;
        }
        return true;
    }

    private List<ModelCapabilityDefinition> definitions(Long modelId) {
        RightHandAiModel model = models.getById(modelId);
        return model == null ? List.of() : definitions(model);
    }

    private List<ModelCapabilityDefinition> definitions(RightHandAiModel model) {
        if (model == null
                || model.getHeartRouteKey() == null
                || model.getHeartRouteKey().isBlank()) return List.of();
        return heartModelRoutes.definitions(model.getHeartRouteKey());
    }

    private static String businessCode(
            String modelCode,
            List<ModelCapabilityDefinition> definitions,
            String functionCode,
            String functionGenerateMode) {
        if (definitions.isEmpty()) return functionGenerateMode;
        String preferred = switch (functionCode) {
            case "main_storyboard_video_edge" -> "start_end_to_video";
            case "main_storyboard_video_image" -> "image_to_video";
            case "main_storyboard_video_grid" ->
                Set.of("agnes-video-2.5", "agnes-video-2.5-flash").contains(modelCode)
                        ? "reference_to_video"
                        : "image_to_video";
            case "main_storyboard_video", "main_storyboard_video_multi_pro" -> "reference_to_video";
            default ->
                functionGenerateMode == null
                        ? null
                        : functionGenerateMode
                                .trim()
                                .toLowerCase(java.util.Locale.ROOT)
                                .replace('-', '_');
        };
        return definitions.stream()
                .filter(cap -> preferred != null && preferred.equals(cap.getCode()))
                .findFirst()
                .orElseGet(() -> definitions.stream()
                        .filter(cap -> Boolean.TRUE.equals(cap.getDefaultCapability()))
                        .findFirst()
                        .orElseThrow())
                .getCode();
    }

    private static void fail(String message) {
        log.info(Messages.get("log.application_core.model.definition.model_business_binding_service.1", message));
        throw new ServiceException(message);
    }
}
