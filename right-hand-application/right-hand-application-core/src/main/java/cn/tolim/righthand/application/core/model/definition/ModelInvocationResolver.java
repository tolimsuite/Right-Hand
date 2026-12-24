package cn.tolim.righthand.application.core.model.definition;

import cn.hutool.core.bean.BeanUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.constants.MediaInternalOptionKeys;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityValidator;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelInvocationResolver {
    public static final Set<String> PRESENTATION_FIELDS = Set.of(
            "supportsTextInput",
            "supportsSystemPrompt",
            "supportsImageInput",
            "supportsMultiImageInput",
            "maxOutputCount",
            "defaultOutputCount",
            "supportsAspectRatio",
            "supportsSizePreset",
            "supportsDuration",
            "supportsFirstFrame",
            "supportsLastFrame",
            "defaultSizeCode",
            "defaultAspectRatio",
            "defaultDurationSeconds",
            "imageRefine");
    private final ModelDefinitionService definitions;
    private final ModelBusinessBindingService businessBindings;

    public AiModelConfigVo select(AiModelConfigVo config, String capabilityCode) {
        return select(config, capabilityCode, null);
    }

    public AiModelConfigVo select(AiModelConfigVo config, String capabilityCode, String bindingCode) {
        if (config == null) return null;
        List<ModelCapabilityDefinition> all = config.getResolvedCapabilities();
        if (all == null) {
            all = definitions.definitions(config.getId());
            if (all.isEmpty())
                fail(Messages.get("error.application_core.model.definition.model_business_binding_service.7"));
            config.setResolvedCapabilities(all);
            Map<String, Object> baseline = new LinkedHashMap<>();
            for (String field : PRESENTATION_FIELDS) baseline.put(field, BeanUtil.getProperty(config, field));
            for (String field : List.of(
                    "realModelCode",
                    "invocationMode",
                    "heartRouteKey",
                    "taskQuerySuffix",
                    "billingMode",
                    "billingRuleJson",
                    "costCredits",
                    "providerScheduleStrategyJson",
                    "supportsCallback",
                    "authHeader",
                    "authPrefix",
                    "extraHeadersJson",
                    "extraQueryJson",
                    "extraBodyJson")) baseline.put(field, BeanUtil.getProperty(config, field));
            config.setInvocationBaseline(baseline);
        }
        String requested = nonblank(capabilityCode) ? capabilityCode : config.getCapabilityCode();
        List<ModelCapabilityDefinition> candidates = ModelCapabilitySelection.candidates(all, requested);
        if (candidates.size() != 1)
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.7"));
        ModelCapabilityDefinition definition = candidates.get(0);
        String requestedBinding = nonblank(bindingCode)
                ? bindingCode
                : Objects.equals(config.getCapabilityCode(), definition.getCode()) ? config.getBindingCode() : null;
        List<ModelProtocolBinding> routes = definition.getBindings().stream()
                .filter(r -> Boolean.TRUE.equals(r.getEnabled()))
                .filter(r -> nonblank(requestedBinding)
                        ? Objects.equals(r.getCode(), requestedBinding)
                        : Boolean.TRUE.equals(r.getDefaultBinding()))
                .toList();
        if (routes.size() != 1)
            fail(Messages.get("error.application_core.model.definition.model_invocation_resolver.1"));
        ModelProtocolBinding route = routes.get(0);
        definition = ModelEffectiveParameterConstraints.resolve(definition, route);
        String effectiveRouteCode = route.getCode();
        route = definition.getBindings().stream()
                .filter(item -> Objects.equals(item.getCode(), effectiveRouteCode))
                .findFirst()
                .orElseThrow();
        config.setResolvedDefinition(definition);
        if (config.getInvocationBaseline() != null)
            config.getInvocationBaseline().forEach((field, value) -> BeanUtil.setProperty(config, field, value));
        config.setCapabilityCode(definition.getCode());
        config.setBindingCode(route.getCode());
        config.setRequestMappings(route.getMappings());
        config.setGenerateMode(definition.getGenerateMode());
        config.setProtocol(route.getProtocol());
        if (nonblank(route.getUpstreamModel())) config.setRealModelCode(route.getUpstreamModel());
        config.setApiSuffix(route.getApiSuffix());
        config.setApiVersion(route.getApiVersion());
        if (nonblank(route.getTaskQuerySuffix())) config.setTaskQuerySuffix(route.getTaskQuerySuffix());
        config.setCapabilityJson(JSON.toJSONString(route.getCapability() == null ? Map.of() : route.getCapability()));
        config.setParamMappingJson(
                JSON.toJSONString(route.getParameterMapping() == null ? Map.of() : route.getParameterMapping()));
        config.setModelExtraBodyJson(
                JSON.toJSONString(route.getFixedParameters() == null ? Map.of() : route.getFixedParameters()));
        if (route.getBillingMode() != null) config.setBillingMode(route.getBillingMode());
        if (route.getBillingRule() != null) config.setBillingRuleJson(JSON.toJSONString(route.getBillingRule()));
        if (route.getCostCredits() != null) config.setCostCredits(route.getCostCredits());
        applyResolvedPresentation(config, definition, route);
        if (config.getInvocationConnection() != null)
            config.getInvocationConnection().accept(config, route);
        return config;
    }

    public void selectBusinessBinding(AiModelConfigVo config, String businessCode, String capability) {
        var matched = businessBindings.forFunction(businessCode).stream()
                .filter(row -> Objects.equals(row.getModelId(), config.getId())
                        && Objects.equals(row.getCapabilityCode(), capability))
                .findFirst();
        String defaults = matched.map(
                        cn.tolim.righthand.application.core.platform.domain.RightHandAiBusinessModelBinding
                                ::getDefaultsJson)
                .orElse(null);
        config.setBindingCode(null);
        select(config, capability, ModelBusinessBindingService.protocolBinding(defaults));
        config.setBusinessDefaultsJson(ModelBusinessBindingService.parameterDefaults(defaults));
    }

    public void normalize(AiModelConfigVo config, Object request) {
        normalize(config, request, false);
    }

    public void normalizePlannedPrompt(AiModelConfigVo config, Object request) {
        normalize(config, request, true);
    }

    private void normalize(AiModelConfigVo config, Object request, boolean promptPending) {
        if (config == null) return;
        String businessCode = BeanUtil.getProperty(request, "businessFuncCode");
        if (nonblank(businessCode)) {
            config.setBusinessDefaultsJson(null);
            String requested = BeanUtil.getProperty(request, "capabilityCode");
            String selected = businessBindings.capability(config.getId(), businessCode, requested);
            selectBusinessBinding(config, businessCode, selected);
        }
        if (config == null || !nonblank(config.getCapabilityCode())) return;
        ModelCapabilityDefinition definition = config.getResolvedDefinition();
        if (definition == null)
            fail(Messages.get("error.application_core.model.definition.model_business_binding_service.7"));
        if (request instanceof MediaVideoGenerateRequest video
                && MinimaxH3Constants.PROTOCOL_VIDEO.equalsIgnoreCase(config.getProtocol())
                && ModelCapabilityResolver.isVideoAspectRatioFollowInput(config)
                && "adaptive".equals(ModelCapabilityResolver.resolveVideoProviderAspectRatio(config))) {
            ModelCapabilityValidator.normalizeVideoAspectRatio(config, video);
            video.setAspectRatio(Boolean.TRUE.equals(config.getSupportsAspectRatio()) ? "adaptive" : null);
        }
        Map<String, Object> parameters = new LinkedHashMap<>(JSON.parseObject(JSON.toJSONString(request)));
        ModelRequestParameters.normalizeAliases(config.getModelType(), definition, parameters);
        if (config.getBusinessDefaultsJson() != null
                && !config.getBusinessDefaultsJson().isBlank()) {
            applyBusinessDefaults(parameters, JSON.parseObject(config.getBusinessDefaultsJson()));
        }
        if (!tokenhubProviderSchema(definition)) {
            ModelParameterValidator.normalize(
                    promptPending ? ModelParameterValidator.withDeferredPrompt(definition) : definition,
                    parameters,
                    true);
        } else if (request instanceof MediaImageGenerateRequest image) {
            rejectUnknownTokenhubOptions(definition, image.getOptions());
            Map<String, Object> schemaValues = tokenhubSchemaValues(definition, image, null);
            ModelParameterValidator.validateRules(definition, schemaValues);
            ModelParameterValidator.validateSuppliedValues(definition, schemaValues);
        } else if (request instanceof MediaVideoGenerateRequest video) {
            rejectUnknownTokenhubOptions(definition, video.getOptions());
            Map<String, Object> schemaValues = tokenhubSchemaValues(definition, null, video);
            ModelParameterValidator.validateRules(definition, schemaValues);
            ModelParameterValidator.validateSuppliedValues(definition, schemaValues);
        }
        for (var parameter :
                definition.getParameters() == null ? List.<ModelParameter>of() : definition.getParameters()) {
            if (parameters.containsKey(parameter.getName()))
                writeParameter(request, parameter.getName(), parameters.get(parameter.getName()));
        }
        BeanUtil.setProperty(request, "capabilityCode", config.getCapabilityCode());
        BeanUtil.setProperty(request, "modelName", config.getModelCode());
        ModelConfiguredRequestBody.apply(config, Map.of(), request);
        BeanUtil.setProperty(
                request,
                "invocationIdentity",
                SecureUtil.sha256(config.getId() + "/" + config.getCapabilityCode() + "/" + config.getBindingCode()
                        + "/" + config.getConfigVersion() + "/" + config.getBusinessDefaultsJson()));
    }

    public void validateVerifiedMaterials(AiModelConfigVo config, MediaVideoGenerateRequest request) {
        if (config == null || !ModelMaterialStatistics.required(config.getResolvedDefinition())) return;
        Map<String, Object> parameters = new LinkedHashMap<>(JSON.parseObject(JSON.toJSONString(request)));
        parameters.put("materials", ModelMaterialStatistics.fromVerifiedVideo(request));
        if (!tokenhubProviderSchema(config.getResolvedDefinition())) {
            ModelParameterValidator.normalize(config.getResolvedDefinition(), parameters);
        } else {
            // TokenHub provider schemas live in options; validate material-dependent rules
            // once the real verified frame/reference counts are known.
            Map<String, Object> ruleValues =
                    request.getOptions() == null ? new LinkedHashMap<>() : new LinkedHashMap<>(request.getOptions());
            ruleValues.put("materials", parameters.get("materials"));
            ModelParameterValidator.validateRules(config.getResolvedDefinition(), ruleValues);
        }
        for (var field : config.getResolvedDefinition().getParameters() == null
                ? List.<ModelParameter>of()
                : config.getResolvedDefinition().getParameters()) {
            if (parameters.containsKey(field.getName()))
                writeParameter(request, field.getName(), parameters.get(field.getName()));
        }
    }

    private static boolean tokenhubProviderSchema(ModelCapabilityDefinition definition) {
        if (definition == null || definition.getBindings() == null) return false;
        return definition.getBindings().stream()
                .map(ModelProtocolBinding::getProtocol)
                .filter(Objects::nonNull)
                .anyMatch(
                        protocol -> protocol.toLowerCase(java.util.Locale.ROOT).startsWith("tokenhub-"));
    }

    private static final Set<String> TOKENHUB_RUNTIME_OPTION_KEYS = Set.of(
            "referenceImages",
            "referenceVideos",
            "referenceVideoDurations",
            "referenceVideoSeconds",
            "inputVideoSeconds",
            "image_references",
            "video_references",
            "audio_references",
            "lastFrameImageUrl",
            "styleId",
            "sourceTaskId",
            "eraseMode",
            "normalizedVideoInputs",
            "referenceManifest",
            "force_single",
            "expectedImageCount",
            "sbzImageGenCtx",
            "sbzVideoGenCtx",
            "parentExecutionTraceId",
            "localRecordId");

    private static void rejectUnknownTokenhubOptions(
            ModelCapabilityDefinition definition, Map<String, Object> options) {
        if (definition == null || options == null || options.isEmpty()) return;
        Set<String> allowed = new java.util.HashSet<>(TOKENHUB_RUNTIME_OPTION_KEYS);
        Set<String> declared = new java.util.HashSet<>();
        if (definition.getParameters() != null) {
            for (ModelParameter field : definition.getParameters()) {
                allowed.add(field.getName());
                declared.add(field.getName());
            }
        }
        // Transport aliases are accepted only when the model actually declares one of the names in the group.
        for (List<String> group : List.of(
                List.of("aspectRatio", "aspect_ratio", "ratio"),
                List.of("size"),
                List.of("n", "expectedImageCount"),
                List.of("negativePrompt", "negative_prompt"),
                List.of("durationSeconds", "duration"),
                List.of("audio", "generate_audio", "generate_audio_switch"),
                List.of("bgm"),
                List.of("audio_type", "audioType"),
                List.of("voice_id", "voiceId"))) {
            if (group.stream().anyMatch(declared::contains)) allowed.addAll(group);
        }
        for (String key : options.keySet()) {
            if (key == null || allowed.contains(key) || MediaInternalOptionKeys.isInternal(key)) continue;
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_invocation_resolver.2", key), 400);
        }
    }

    private static Map<String, Object> tokenhubSchemaValues(
            ModelCapabilityDefinition definition, MediaImageGenerateRequest image, MediaVideoGenerateRequest video) {
        Map<String, Object> values = new LinkedHashMap<>();
        Map<String, Object> options = image != null ? image.getOptions() : video == null ? null : video.getOptions();
        if (options != null) values.putAll(options);
        Set<String> declared = new java.util.HashSet<>();
        if (definition.getParameters() != null) {
            for (ModelParameter parameter : definition.getParameters()) declared.add(parameter.getName());
        }
        if (image != null) {
            if (image.getSize() != null) putIfDeclared(values, declared, "size", image.getSize());
            if (image.getExpectedImageCount() != null) {
                putIfDeclared(values, declared, "n", image.getExpectedImageCount());
                putIfDeclared(values, declared, "expectedImageCount", image.getExpectedImageCount());
            }
            if (image.getNegativePrompt() != null) {
                putIfDeclared(values, declared, "negative_prompt", image.getNegativePrompt());
                putIfDeclared(values, declared, "negativePrompt", image.getNegativePrompt());
            }
            for (String name : List.of("ratio", "aspect_ratio", "aspectRatio")) {
                Object value = options == null ? null : options.get(name);
                if (value != null) putIfDeclared(values, declared, name, value);
                // studioCanvasImageParameters normalizes aspect_ratio to the aspectRatio alias in options.
                if (value == null
                        && options != null
                        && options.get("aspectRatio") != null
                        && !"aspectRatio".equals(name))
                    putIfDeclared(values, declared, name, options.get("aspectRatio"));
            }
        }
        if (video != null) {
            if (video.getDurationSeconds() != null) {
                putIfDeclared(values, declared, "duration", video.getDurationSeconds());
                putIfDeclared(values, declared, "durationSeconds", video.getDurationSeconds());
            }
            if (video.getAspectRatio() != null && !video.getAspectRatio().isBlank()) {
                for (String name : List.of("ratio", "aspect_ratio", "aspectRatio")) {
                    putIfDeclared(values, declared, name, video.getAspectRatio());
                }
            }
            if (video.getAudio() != null) {
                for (String name : List.of("audio", "generate_audio", "generate_audio_switch")) {
                    putIfDeclared(values, declared, name, video.getAudio());
                }
            }
            if (video.getBgm() != null) putIfDeclared(values, declared, "bgm", video.getBgm());
            if (video.getAudioType() != null) {
                putIfDeclared(values, declared, "audio_type", video.getAudioType());
                putIfDeclared(values, declared, "audioType", video.getAudioType());
            }
            if (video.getVoiceId() != null) {
                putIfDeclared(values, declared, "voice_id", video.getVoiceId());
                putIfDeclared(values, declared, "voiceId", video.getVoiceId());
            }
        }
        if (image != null) values.put("materials", ModelMaterialStatistics.fromImageRequest(image));
        return values;
    }

    private static void putIfDeclared(Map<String, Object> values, Set<String> declared, String name, Object value) {
        if (declared.contains(name)) values.putIfAbsent(name, value);
    }

    public static void applyPresentation(Object target, Map<String, Object> presentation) {
        if (presentation == null) return;
        for (String field : PRESENTATION_FIELDS)
            if (presentation.containsKey(field)) BeanUtil.setProperty(target, field, presentation.get(field));
    }

    public static void applyResolvedPresentation(
            Object target, ModelCapabilityDefinition definition, ModelProtocolBinding route) {
        ModelSchemaPresentation.apply(target, definition);
        applyPresentation(target, definition.getPresentation());
        if (route != null) applyPresentation(target, route.getPresentation());
    }

    private static void writeParameter(Object request, String name, Object value) {
        String target = name;
        var field = cn.hutool.core.util.ReflectUtil.getField(request.getClass(), target);
        if (field == null) {
            // Heart capability schemas use vendor field names (duration / aspect_ratio / generate_audio ...).
            // Only map aliases that correspond to a real transport field on this request DTO. Other
            // schema-only fields remain in `options` and must not crash quote/preparation.
            target = switch (name) {
                case "duration", "durationSeconds" -> "durationSeconds";
                case "ratio", "aspect_ratio", "aspectRatio" -> "aspectRatio";
                case "generate_audio", "generate_audio_switch", "audio" -> "audio";
                case "expectedImageCount", "n" -> "expectedImageCount";
                case "size" -> "size";
                case "negative_prompt", "negativePrompt" -> "negativePrompt";
                default -> null;
            };
            if (target == null) return;
            field = cn.hutool.core.util.ReflectUtil.getField(request.getClass(), target);
            if (field == null) return;
            // Never let a schema default overwrite an explicit transport value already built by the caller.
            if (cn.hutool.core.util.ReflectUtil.getField(request.getClass(), name) == null
                    && BeanUtil.getProperty(request, target) != null) return;
        }
        if (field != null && (value instanceof Map<?, ?> || value instanceof List<?>)) {
            value = JSON.parseObject(JSON.toJSONString(value), field.getGenericType());
        }
        BeanUtil.setProperty(request, target, value);
    }

    @SuppressWarnings("unchecked")
    private static void applyBusinessDefaults(Map<String, Object> parameters, Map<String, Object> defaults) {
        defaults.forEach((key, value) -> {
            Object current = parameters.get(key);
            if (current == null) parameters.put(key, value);
            else if (current instanceof Map<?, ?> currentMap && value instanceof Map<?, ?> defaultMap)
                applyBusinessDefaults((Map<String, Object>) currentMap, (Map<String, Object>) defaultMap);
        });
    }

    private static boolean nonblank(String value) {
        return value != null && !value.isBlank();
    }

    private static void fail(String message) {
        log.info(Messages.get("log.application_core.model.definition.model_invocation_resolver.1", message));
        throw MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.reject(message);
    }
}
