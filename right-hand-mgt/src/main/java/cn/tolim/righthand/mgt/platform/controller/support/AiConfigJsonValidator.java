package cn.tolim.righthand.mgt.platform.controller.support;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.media.constants.AgnesConstants;
import cn.tolim.righthand.application.core.media.constants.ConfigurableAsyncMediaConstants;
import cn.tolim.righthand.application.core.media.constants.DashscopeConstants;
import cn.tolim.righthand.application.core.media.constants.MinimaxH3Constants;
import cn.tolim.righthand.application.core.media.constants.ViduConstants;
import cn.tolim.righthand.application.core.media.constants.VolcengineConstants;
import cn.tolim.righthand.application.core.media.provider.ReferenceAudioLimiter;
import cn.tolim.righthand.application.core.media.provider.ViduCallbackSupport;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.service.support.ModelBillingRuleValidator;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class AiConfigJsonValidator {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final Set<String> REFERENCE_AUDIO_PROVIDER_CODES = Set.of(VolcengineConstants.PROVIDER_CODE);

    private static final Set<String> REFERENCE_AUDIO_PROTOCOLS = Set.of(
            VolcengineConstants.PROTOCOL_SEEDANCE_VIDEO,
            MinimaxH3Constants.PROTOCOL_VIDEO,
            ConfigurableAsyncMediaConstants.PROTOCOL_VIDEO,
            "tencent-ci-async-media",
            "dmc-h3-video");

    private static final Set<String> CONFIGURABLE_VIDEO_AUDIO_FIELDS =
            Set.of("audio", "generate_audio", ConfigurableAsyncMediaConstants.UPSTREAM_AUDIO_FIELD_NONE);

    private static final String ERR_INVALID_JSON = "JSON格式错";

    private static final String ERR_INVALID_CALLBACK = "回调地址错误";

    private static final String ERR_INVALID_REFERENCE_AUDIO = "音频配置错误";

    private static final String ERR_INVALID_AUDIO_FIELD = "音频字段错误";

    private AiConfigJsonValidator() {}

    public static void validate(RightHandAiProvider provider) {
        if (provider == null) {
            return;
        }
        provider.setExtraBody(sanitizeRuntimeTextOptions(provider.getExtraBody()));
        validateJsonObjectIfPresent("schedule_strategy_json", provider.getScheduleStrategyJson());
        validateQueryFailureLimit(provider.getScheduleStrategyJson());
        validateJsonObjectIfPresent("extra_headers", provider.getExtraHeaders());
        validateJsonObjectIfPresent("extra_body", provider.getExtraBody());
        validateJsonObjectIfPresent("extra_query", provider.getExtraQuery());
        validateViduCallback(provider);
    }

    private static void validateQueryFailureLimit(String json) {
        if (StrUtil.isBlank(json)) return;
        try {
            JsonNode value = OBJECT_MAPPER.readTree(json).get("maxConsecutiveQueryFailures");
            if (value != null
                    && (!value.isIntegralNumber()
                            || !value.canConvertToInt()
                            || value.intValue() < 1
                            || value.intValue() > 100))
                throw new ServiceException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.1"));
        } catch (java.io.IOException invalid) {
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.2"));
        }
    }

    private static void validateViduCallback(RightHandAiProvider provider) {
        if (!"vidu".equalsIgnoreCase(StrUtil.trim(provider.getProviderCode()))
                || !Boolean.TRUE.equals(provider.getSupportsCallback())) {
            return;
        }
        String callbackUrl = null;
        try {
            JsonNode strategy = OBJECT_MAPPER.readTree(provider.getScheduleStrategyJson());
            callbackUrl =
                    strategy == null ? null : strategy.path("callbackBaseUrl").asText(null);
            if (!ViduCallbackSupport.isValidCallbackBaseUrl(callbackUrl)) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.3"));
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.1", callbackUrl, e.getMessage()));
            throw new ServiceException(ERR_INVALID_CALLBACK);
        }
    }

    public static void validate(RightHandAiModel model, String providerCode) {
        validate(model, providerCode, false);
    }

    public static void validate(RightHandAiModel model, String providerCode, boolean adapterSupportsReferenceAudio) {
        if (model == null) {
            return;
        }
        model.setExtraBody(sanitizeRuntimeTextOptions(model.getExtraBody()));
        model.setCapabilityJson(
                cn.tolim.righthand.application.core.platform.service.support.MediaCapabilityNormalizer.normalizeJson(
                        model.getCapabilityJson()));
        validateJsonObjectIfPresent("billing_rule_json", model.getBillingRuleJson());
        validateJsonObjectIfPresent("schedule_strategy_json", model.getScheduleStrategyJson());
        validateQueryFailureLimit(model.getScheduleStrategyJson());
        validateJsonObjectIfPresent("capability_json", model.getCapabilityJson());
        validateJsonObjectIfPresent("param_mapping_json", model.getParamMappingJson());
        validateJsonObjectIfPresent("extra_body", model.getExtraBody());
        ModelBillingRuleValidator.validate(model);
        validateCapability(model, providerCode, adapterSupportsReferenceAudio);
    }

    public static void validate(
            RightHandAiModel model,
            String providerCode,
            java.util.function.Predicate<String> referenceAudioDeliverable) {
        if (model == null) return;
        validate(model, providerCode, referenceAudioDeliverable.test(model.getProtocol()));
        if (model.getCapabilities() == null) return;
        for (int ci = 0; ci < model.getCapabilities().size(); ci++) {
            var capability = model.getCapabilities().get(ci);
            if (capability == null || capability.getBindings() == null) continue;
            for (int ri = 0; ri < capability.getBindings().size(); ri++) {
                var route = capability.getBindings().get(ri);
                if (route == null) continue;
                RightHandAiModel projected = new RightHandAiModel();
                cn.hutool.core.bean.BeanUtil.copyProperties(model, projected);
                projected.setProtocol(route.getProtocol());
                projected.setGenerateMode(capability.getGenerateMode());
                if (route.getUpstreamModel() != null) projected.setRealModelCode(route.getUpstreamModel());
                route.setCapability(
                        cn.tolim.righthand.application.core.platform.service.support.MediaCapabilityNormalizer
                                .normalize(route.getCapability()));
                projected.setCapabilityJson(OBJECT_MAPPER
                        .valueToTree(route.getCapability() == null ? Map.of() : route.getCapability())
                        .toString());
                try {
                    validateCapability(projected, providerCode, referenceAudioDeliverable.test(route.getProtocol()));
                } catch (ServiceException ex) {
                    String path = "capabilities[" + ci + "].bindings[" + ri + "]";
                    String message = ex.getMessage();
                    throw new ServiceException(
                            message.contains("capabilityJson")
                                    ? message.replace("capabilityJson", path + ".capability")
                                    : path + "：" + message);
                }
            }
        }
    }

    public static void validateCapability(
            RightHandAiModel model, String providerCode, boolean adapterSupportsReferenceAudio) {
        model.setCapabilityJson(
                cn.tolim.righthand.application.core.platform.service.support.MediaCapabilityNormalizer.normalizeJson(
                        model.getCapabilityJson()));
        validateJsonObjectIfPresent("capability_json", model.getCapabilityJson());
        validateMediaCapability(model.getCapabilityJson());
        validateTextCapability(model);
        validateViduModelCallback(model);
        validateConfigurableVideoAudioField(model);
        validateConfigurableVideoResolutionMapping(model);
        validateReferenceAudioCapability(model, providerCode, adapterSupportsReferenceAudio);
    }

    private static void validateConfigurableVideoAudioField(RightHandAiModel model) {
        if (!Objects.equals(ConfigurableAsyncMediaConstants.PROTOCOL_VIDEO, model.getProtocol())
                || StrUtil.isBlank(model.getCapabilityJson())) {
            return;
        }
        try {
            JsonNode capability = OBJECT_MAPPER.readTree(model.getCapabilityJson());
            JsonNode fieldNode = capability == null
                    ? null
                    : capability.get(ConfigurableAsyncMediaConstants.CAPABILITY_UPSTREAM_AUDIO_FIELD);
            if (fieldNode == null || fieldNode.isNull()) {
                return;
            }
            String field = fieldNode.isTextual() ? StrUtil.trim(fieldNode.asText()) : null;
            boolean invalid = !CONFIGURABLE_VIDEO_AUDIO_FIELDS.contains(field)
                    || (Objects.equals(ConfigurableAsyncMediaConstants.UPSTREAM_AUDIO_FIELD_NONE, field)
                            && capability
                                    .path(ConfigurableAsyncMediaConstants.CAPABILITY_FORCE_GENERATE_AUDIO)
                                    .asBoolean(false));
            if (invalid) {
                log.error(Messages.get(
                        "log.mgt.platform.controller.support.ai_config_json_validator.2",
                        model.getModelCode(),
                        field,
                        capability
                                .path(ConfigurableAsyncMediaConstants.CAPABILITY_FORCE_GENERATE_AUDIO)
                                .asBoolean(false)));
                throw new ServiceException(ERR_INVALID_AUDIO_FIELD);
            }
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.3",
                    model.getModelCode(),
                    e.getMessage()));
            throw new ServiceException(ERR_INVALID_AUDIO_FIELD);
        }
    }

    private static void validateConfigurableVideoResolutionMapping(RightHandAiModel model) {
        if (!Objects.equals(ConfigurableAsyncMediaConstants.PROTOCOL_VIDEO, model.getProtocol())
                || StrUtil.isBlank(model.getCapabilityJson())) {
            return;
        }
        try {
            JsonNode capability = OBJECT_MAPPER.readTree(model.getCapabilityJson());
            JsonNode fixed = capability == null
                    ? null
                    : capability.get(ConfigurableAsyncMediaConstants.CAPABILITY_UPSTREAM_RESOLUTION);
            JsonNode mapping = capability == null
                    ? null
                    : capability.get(ConfigurableAsyncMediaConstants.CAPABILITY_UPSTREAM_RESOLUTION_MAP);
            if (mapping == null || mapping.isNull()) {
                return;
            }
            if (!mapping.isObject() || (fixed != null && !fixed.isNull() && mapping.size() > 0)) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.4"));
            }
            JsonNode sizeOptions = capability.get("sizeOptions");
            var fields = mapping.fields();
            while (fields.hasNext()) {
                Map.Entry<String, JsonNode> entry = fields.next();
                String source = StrUtil.trim(entry.getKey());
                String target = entry.getValue().isTextual()
                        ? StrUtil.trim(entry.getValue().asText())
                        : null;
                if (StrUtil.isBlank(source) || StrUtil.isBlank(target) || !containsIgnoreCase(sizeOptions, source)) {
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.5"));
                }
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.4",
                    model.getModelCode(),
                    e.getMessage()));
            throw new ServiceException(Messages.get("error.mgt.config.mps.controller.mps_config_controller.9"));
        }
    }

    private static boolean containsIgnoreCase(JsonNode values, String expected) {
        if (values == null || !values.isArray()) {
            return false;
        }
        for (JsonNode value : values) {
            if (value.isTextual() && expected.equalsIgnoreCase(StrUtil.trim(value.asText()))) {
                return true;
            }
        }
        return false;
    }

    private static void validateViduModelCallback(RightHandAiModel model) {
        boolean viduProtocol = Objects.equals(ViduConstants.PROTOCOL_IMAGE, model.getProtocol())
                || Objects.equals(ViduConstants.PROTOCOL_VIDEO, model.getProtocol());
        if (!viduProtocol || StrUtil.isBlank(model.getScheduleStrategyJson())) {
            return;
        }
        String callbackUrl = null;
        try {
            JsonNode strategy = OBJECT_MAPPER.readTree(model.getScheduleStrategyJson());
            callbackUrl =
                    strategy == null ? null : strategy.path("callbackBaseUrl").asText(null);
            if (StrUtil.isNotBlank(callbackUrl) && !ViduCallbackSupport.isValidCallbackBaseUrl(callbackUrl)) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.3"));
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.5",
                    model.getModelCode(),
                    callbackUrl,
                    e.getMessage()));
            throw new ServiceException(ERR_INVALID_CALLBACK);
        }
    }

    private static void validateReferenceAudioCapability(
            RightHandAiModel model, String providerCode, boolean adapterSupportsReferenceAudio) {
        if (StrUtil.isBlank(model.getCapabilityJson())) {
            return;
        }
        JsonNode capability;
        try {
            capability = OBJECT_MAPPER.readTree(model.getCapabilityJson());
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.6",
                    model.getModelCode(),
                    e.getMessage()));
            throw new ServiceException(ERR_INVALID_JSON);
        }
        if (Objects.isNull(capability)
                || !capability.path("supportsReferenceAudio").asBoolean(false)) {
            return;
        }
        String reason =
                resolveReferenceAudioConfigError(model, providerCode, capability, adapterSupportsReferenceAudio);
        if (StrUtil.isNotBlank(reason)) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.7", model.getModelCode(), reason));
            throw new ServiceException(ERR_INVALID_REFERENCE_AUDIO);
        }
    }

    private static String resolveReferenceAudioConfigError(
            RightHandAiModel model, String providerCode, JsonNode capability, boolean adapterSupportsReferenceAudio) {
        if (!Objects.equals("video", StrUtil.trim(model.getModelType()))) {
            return "仅视频模型可开启参考音频";
        }
        boolean deliverable = adapterSupportsReferenceAudio
                || REFERENCE_AUDIO_PROVIDER_CODES.contains(normalizeCode(providerCode))
                || REFERENCE_AUDIO_PROTOCOLS.contains(normalizeCode(model.getProtocol()))
                || isAgnes25Model(model, providerCode)
                || isWan3DashscopeModel(model)
                || ("vidu".equals(normalizeCode(providerCode))
                        && "vidu-video".equals(normalizeCode(model.getProtocol()))
                        && "viduq4-preview"
                                .equals(normalizeCode(
                                        StrUtil.blankToDefault(model.getRealModelCode(), model.getModelCode())))
                        && "reference_to_video".equals(normalizeCode(model.getGenerateMode())))
                || ("tokendance".equals(normalizeCode(providerCode))
                        && Set.of(
                                        "tokendance:seedance:generations",
                                        "tokendance:wan3:video-synthesis",
                                        "tokendance:minimax:video_generation_v2")
                                .contains(normalizeCode(model.getProtocol())));
        if (!deliverable) {
            return "服务商未实现参考音频下发: providerCode=" + providerCode + ", protocol=" + model.getProtocol();
        }
        boolean generatedAudioRequired = !capability.has(ReferenceAudioLimiter.KEY_REQUIRES_GENERATED_AUDIO)
                || capability
                        .path(ReferenceAudioLimiter.KEY_REQUIRES_GENERATED_AUDIO)
                        .asBoolean(true);
        if (generatedAudioRequired && !capability.path("supportsAudio").asBoolean(false)) {
            return "参考音频依赖音画同出,需先开启 supportsAudio";
        }
        int maxReferenceAudios = capability.path("maxReferenceAudios").asInt(0);
        if (maxReferenceAudios == 0 || maxReferenceAudios < -1) {
            return "maxReferenceAudios 必须为-1或正整数";
        }
        BigDecimal minSeconds = referenceAudioSeconds(capability, "referenceAudioMinDurationSeconds");
        BigDecimal maxSeconds = referenceAudioSeconds(capability, "referenceAudioMaxDurationSeconds");
        BigDecimal maxTotalSeconds = referenceAudioSeconds(capability, "referenceAudioMaxTotalDurationSeconds");
        if (minSeconds.signum() < 0
                || maxSeconds.signum() < 0
                || maxTotalSeconds.signum() < 0
                || (minSeconds.signum() > 0 && maxSeconds.signum() > 0 && maxSeconds.compareTo(minSeconds) < 0)
                || (minSeconds.signum() > 0
                        && maxTotalSeconds.signum() > 0
                        && maxTotalSeconds.compareTo(minSeconds) < 0)) {
            return "时长区间非法: min=" + minSeconds + ", max=" + maxSeconds + ", total=" + maxTotalSeconds;
        }
        List<String> formats = new ArrayList<>();
        JsonNode formatNode = capability.path("referenceAudioFormats");
        if (formatNode.isArray()) {
            formatNode.forEach(item -> {
                if (item.isTextual() && StrUtil.isNotBlank(item.asText())) {
                    formats.add(item.asText());
                }
            });
        }
        if (formats.isEmpty()) {
            return "referenceAudioFormats 不能为空";
        }
        if (formats.contains("*") && formats.size() > 1) {
            return "通配格式必须单独配置";
        }
        boolean tencentCiMedia = "tencent_ci_media".equals(normalizeCode(providerCode))
                && "tencent-ci-async-media".equals(normalizeCode(model.getProtocol()));
        List<String> unsupported = formats.stream()
                .filter(format -> !"*".equals(format))
                .filter(format -> !ReferenceAudioLimiter.isProbeableFormat(format)
                        && !(tencentCiMedia && Set.of("flac", "amr").contains(normalizeCode(format))))
                .toList();
        if (!unsupported.isEmpty()) {
            return "格式无法解析时长: " + unsupported + ", 可选=" + ReferenceAudioLimiter.probeableFormats();
        }
        return null;
    }

    private static BigDecimal referenceAudioSeconds(JsonNode capability, String key) {
        JsonNode value = capability.get(key);
        if (value == null || value.isNull()) return BigDecimal.ZERO;
        if (!value.isNumber())
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.6"));
        return value.decimalValue();
    }

    private static boolean isAgnes25Model(RightHandAiModel model, String providerCode) {
        boolean routedToAgnes = AgnesConstants.PROVIDER_CODE.equalsIgnoreCase(StrUtil.trim(providerCode))
                || AgnesConstants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(model.getProtocol()));
        if (!routedToAgnes) {
            return false;
        }
        String upstream = StrUtil.blankToDefault(model.getRealModelCode(), model.getModelCode());
        String normalized = normalizeCode(upstream);
        return "agnes-video-2.5".equals(normalized) || "agnes-video-2.5-flash".equals(normalized);
    }

    private static boolean isWan3DashscopeModel(RightHandAiModel model) {
        if (model == null || !DashscopeConstants.PROTOCOL_VIDEO.equalsIgnoreCase(StrUtil.trim(model.getProtocol()))) {
            return false;
        }
        String upstream = StrUtil.blankToDefault(model.getRealModelCode(), model.getModelCode());
        String normalized = normalizeCode(upstream);
        return DashscopeConstants.MODEL_WAN3.equals(normalized)
                || DashscopeConstants.MODEL_WAN3_PRIME.equals(normalized);
    }

    private static String normalizeCode(String code) {
        return StrUtil.trimToEmpty(code).toLowerCase(Locale.ROOT);
    }

    private static void validateJsonObjectIfPresent(String fieldName, String raw) {
        if (StrUtil.isBlank(raw)) {
            return;
        }
        String trimmed = raw.trim();
        if (!trimmed.startsWith("{") || !trimmed.endsWith("}")) {
            throw structuredError(fieldName, "顶层非 JSON 对象", "length=" + trimmed.length());
        }
        try {
            OBJECT_MAPPER.readTree(trimmed);
        } catch (Exception e) {
            throw structuredError(fieldName, e.getClass().getSimpleName(), "length=" + trimmed.length());
        }
    }

    private static void validateMediaCapability(String raw) {
        if (StrUtil.isBlank(raw)) return;
        try {
            JsonNode root = OBJECT_MAPPER.readTree(raw);
            if (!root.isObject())
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.7"));
            validateMediaCapabilityObject(root, "capabilityJson");
            JsonNode scenes = root.path("sceneRules");
            if (!scenes.isMissingNode() && !scenes.isNull() && !scenes.isObject())
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.8"));
            if (scenes.isObject()) {
                var fields = scenes.fields();
                while (fields.hasNext()) {
                    var field = fields.next();
                    JsonNode scene = field.getValue();
                    String path = "capabilityJson.sceneRules." + field.getKey();
                    if (scene.isNull()) continue;
                    if (!scene.isObject())
                        throw new IllegalArgumentException(
                                Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.9"));
                    validateMediaCapabilityObject(scene, path);
                }
            }
        } catch (IllegalArgumentException ex) {
            log.info(Messages.get("log.mgt.platform.controller.support.ai_config_json_validator.8", ex.getMessage()));
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.10"));
        } catch (Exception ex) {
            log.info(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.8",
                    ex.getClass().getSimpleName()));
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.11"));
        }
    }

    private static void validateMediaCapabilityObject(JsonNode capability, String path) {
        for (String kind : List.of("Images", "Videos", "Audios")) {
            validateMediaCount(capability, "minReference" + kind, 0, path);
            validateMediaCount(capability, "maxReference" + kind, -1, path);
            JsonNode min = capability.get("minReference" + kind);
            JsonNode max = capability.get("maxReference" + kind);
            if (min != null
                    && !min.isNull()
                    && max != null
                    && !max.isNull()
                    && max.decimalValue().signum() >= 0
                    && min.decimalValue().compareTo(max.decimalValue()) > 0)
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.12"));
        }
        validateMediaCount(capability, "maxReferenceMaterials", -1, path);
        for (String prefix : List.of("referenceImage", "referenceVideo", "referenceAudio")) {
            for (String suffix : List.of(
                    "MinDurationSeconds",
                    "MaxDurationSeconds",
                    "MaxTotalDurationSeconds",
                    "MaxFileSizeMb",
                    "MinDimensionPixels",
                    "MaxDimensionPixels",
                    "MinPixels",
                    "MaxPixels",
                    "MinWidth",
                    "MaxWidth",
                    "MinHeight",
                    "MaxHeight",
                    "MinAspectRatio",
                    "MaxAspectRatio",
                    "MinFps",
                    "MaxFps")) {
                String field = prefix + suffix;
                JsonNode value = capability.get(field);
                if (value != null
                        && !value.isNull()
                        && (!value.isNumber() || value.decimalValue().signum() < 0)) {
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.13"));
                }
            }
            for (String suffix :
                    List.of("DurationSeconds", "DimensionPixels", "Pixels", "Width", "Height", "AspectRatio", "Fps")) {
                JsonNode min = capability.get(prefix + "Min" + suffix);
                JsonNode max = capability.get(prefix + "Max" + suffix);
                if (min != null
                        && !min.isNull()
                        && max != null
                        && !max.isNull()
                        && max.decimalValue().signum() > 0
                        && min.decimalValue().compareTo(max.decimalValue()) > 0)
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.14"));
            }
            JsonNode formats = capability.get(prefix + "Formats");
            if (formats != null && !formats.isNull()) {
                if (!formats.isArray())
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.15"));
                for (JsonNode format : formats) {
                    if (!format.isTextual()
                            || format.asText().isBlank()
                            || "*".equals(format.asText()) && formats.size() != 1)
                        throw new IllegalArgumentException(
                                Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.16"));
                }
            }
        }
        for (String field : List.of("maxInputMediaTotalFileSizeMb", "maxInputOutputVideoDurationSeconds")) {
            JsonNode value = capability.get(field);
            if (value != null
                    && !value.isNull()
                    && (!value.isNumber() || value.decimalValue().signum() < 0))
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.13"));
        }
    }

    private static void validateMediaCount(JsonNode capability, String field, int minimum, String path) {
        JsonNode value = capability.get(field);
        if (value != null
                && !value.isNull()
                && (!value.isNumber()
                        || value.decimalValue().stripTrailingZeros().scale() > 0
                        || value.decimalValue().compareTo(BigDecimal.valueOf(minimum)) < 0
                        || value.decimalValue().compareTo(BigDecimal.valueOf(Integer.MAX_VALUE)) > 0))
            throw new IllegalArgumentException(path + "." + field
                    + Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.27")
                    + (minimum == -1
                            ? Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.28")
                            : Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.29")));
    }

    private static void validateTextCapability(RightHandAiModel model) {
        if (!Objects.equals("text", StrUtil.trim(model.getModelType())) || StrUtil.isBlank(model.getCapabilityJson())) {
            return;
        }
        try {
            JsonNode capability = OBJECT_MAPPER.readTree(model.getCapabilityJson());
            Set<String> supportedModalities = Set.of("TEXT", "IMAGE", "VIDEO", "AUDIO", "DOCUMENT");
            JsonNode modalities = capability.path("inputModalities");
            if (modalities.isArray()) {
                for (JsonNode modality : modalities) {
                    if (!modality.isTextual()
                            || !supportedModalities.contains(
                                    modality.asText().trim().toUpperCase(Locale.ROOT))) {
                        throw new IllegalArgumentException(
                                Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.17"));
                    }
                }
            }
            JsonNode outputModalities = capability.path("outputModalities");
            if (outputModalities.isArray()) {
                for (JsonNode modality : outputModalities) {
                    if (!modality.isTextual()
                            || !supportedModalities.contains(
                                    modality.asText().trim().toUpperCase(Locale.ROOT))) {
                        throw new IllegalArgumentException(
                                Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.18"));
                    }
                }
            }
            for (String field : List.of("maxInputImages", "maxInputVideos", "maxInputAudios", "maxInputDocuments")) {
                JsonNode value = capability.get(field);
                if (value != null && !value.isNull() && (!value.isIntegralNumber() || value.asInt() < -1)) {
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.19"));
                }
            }
            validateTextModalityCount(capability, "IMAGE", "maxInputImages");
            validateTextModalityCount(capability, "VIDEO", "maxInputVideos");
            validateTextModalityCount(capability, "AUDIO", "maxInputAudios");
            validateTextModalityCount(capability, "DOCUMENT", "maxInputDocuments");
            for (String field : List.of(
                    "maxInputImageFileSizeMb",
                    "maxInputVideoFileSizeMb",
                    "maxInputAudioFileSizeMb",
                    "maxInputDocumentFileSizeMb",
                    "maxInputVideoDurationSeconds",
                    "maxInputAudioDurationSeconds",
                    "maxInputVideoTotalDurationSeconds",
                    "maxInputAudioTotalDurationSeconds",
                    "maxInputMediaTotalFileSizeMb")) {
                JsonNode value = capability.get(field);
                if (value != null
                        && !value.isNull()
                        && (!value.isNumber() || value.decimalValue().signum() < 0)) {
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.19"));
                }
            }
            for (String field : List.of(
                    "maxInputDocumentPages",
                    "contextWindowTokens",
                    "maxOutputTokens",
                    "defaultReasoningBudgetTokens",
                    "maxReasoningBudgetTokens")) {
                JsonNode value = capability.get(field);
                if (value != null && !value.isNull() && (!value.isIntegralNumber() || value.asLong() < 0L)) {
                    throw new IllegalArgumentException(
                            Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.19"));
                }
            }
            Set<String> levels = new java.util.LinkedHashSet<>();
            Set<String> supportedLevels = Objects.equals("deepseek:chat-completions", model.getProtocol())
                    ? Set.of("minimal", "low", "medium", "high", "xhigh", "max", "ultra")
                    : Set.of("minimal", "low", "medium", "high", "xhigh", "max");
            JsonNode allowed = capability.path("allowedReasoningLevels");
            if (allowed.isArray()) {
                allowed.forEach(value -> {
                    if (value.isTextual() && StrUtil.isNotBlank(value.asText())) {
                        String level = value.asText().trim().toLowerCase(Locale.ROOT);
                        if (!supportedLevels.contains(level)) {
                            throw new IllegalArgumentException(
                                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.20"));
                        }
                        levels.add(level);
                    }
                });
            }
            String defaultLevel = capability.path("defaultReasoningLevel").asText(null);
            if (StrUtil.isNotBlank(defaultLevel)
                    && !levels.isEmpty()
                    && !levels.contains(defaultLevel.trim().toLowerCase(Locale.ROOT))) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.21"));
            }
            boolean supportsReasoning = capability.path("supportsReasoning").asBoolean(false);
            if (!supportsReasoning
                    && (capability.path("supportsReasoningBudget").asBoolean(false)
                            || capability.path("supportsReasoningContent").asBoolean(false)
                            || capability.path("returnsReasoningContent").asBoolean(false)
                            || StrUtil.isNotBlank(defaultLevel)
                            || !levels.isEmpty())) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.22"));
            }
            int defaultBudget = capability.path("defaultReasoningBudgetTokens").asInt(0);
            int maxBudget = capability.path("maxReasoningBudgetTokens").asInt(0);
            if ((!capability.path("supportsReasoningBudget").asBoolean(false) && defaultBudget > 0)
                    || (maxBudget > 0 && defaultBudget > maxBudget)) {
                throw new IllegalArgumentException(
                        Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.23"));
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.mgt.platform.controller.support.ai_config_json_validator.9",
                    model.getModelCode(),
                    e.getMessage()));
            throw new ServiceException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.24"));
        }
    }

    private static void validateTextModalityCount(JsonNode capability, String modality, String countField) {
        boolean declared = containsIgnoreCase(capability.path("inputModalities"), modality)
                || capability
                        .path("supports" + modality.substring(0, 1)
                                + modality.substring(1).toLowerCase(Locale.ROOT) + "Input")
                        .asBoolean(false);
        JsonNode value = capability.get(countField);
        if (value == null || value.isNull()) {
            return;
        }
        int count = value.asInt();
        if (declared && count == 0) {
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.25"));
        }
        if (!declared && count != 0) {
            throw new IllegalArgumentException(
                    Messages.get("error.mgt.platform.controller.support.ai_config_json_validator.26"));
        }
    }

    private static String sanitizeRuntimeTextOptions(String raw) {
        if (StrUtil.isBlank(raw)) {
            return raw;
        }
        try {
            JsonNode root = OBJECT_MAPPER.readTree(raw);
            if (root == null || !root.isObject()) {
                return raw;
            }
            var object = (com.fasterxml.jackson.databind.node.ObjectNode) root;
            for (String key : List.of(
                    "stream",
                    "stream_options",
                    "enable_thinking",
                    "thinking",
                    "thinking_budget",
                    "reasoning_effort",
                    "thinking_level",
                    "thinkingConfig")) {
                object.remove(key);
            }
            JsonNode template = object.get("chat_template_kwargs");
            if (template != null && template.isObject()) {
                ((com.fasterxml.jackson.databind.node.ObjectNode) template).remove("enable_thinking");
                if (template.isEmpty()) {
                    object.remove("chat_template_kwargs");
                }
            }
            return object.isEmpty() ? null : OBJECT_MAPPER.writeValueAsString(object);
        } catch (Exception ignored) {
            return raw;
        }
    }

    private static ServiceException structuredError(String fieldName, String reason, String preview) {
        Map<String, Object> ctx = new LinkedHashMap<>();
        ctx.put("field", fieldName);
        ctx.put("reason", reason);
        ctx.put("preview", preview);
        log.error(Messages.get("log.mgt.platform.controller.support.ai_config_json_validator.10", ctx));
        return new ServiceException(ERR_INVALID_JSON);
    }
}
