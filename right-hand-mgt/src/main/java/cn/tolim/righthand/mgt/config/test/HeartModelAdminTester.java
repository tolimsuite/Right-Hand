package cn.tolim.righthand.mgt.config.test;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.heart.HeartGatewayHttpClient;
import cn.tolim.righthand.application.core.heart.HeartGatewayProperties;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.communal.config.test.ConfigTestResult;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/**
 * Admin-only verification for HEART-routed image/video/audio models.
 *
 * <p>This sends the same minimal generation request as HeartOrchestrationService, but directly to Heart and
 * without creating a RightHand media task or billing record. It never calls a legacy vendor protocol client.
 * Models that require input material (images, audio URLs, etc.) are reported as not automatically verifiable.
 */
@Slf4j
@Service
@RequiredArgsConstructor
public class HeartModelAdminTester {
    private static final String KEY_PREFIX = "mgt.config.test.heart_model_admin_tester.";
    private static final Set<String> TESTABLE_TYPES = Set.of("image", "video", "audio");
    private static final Set<String> PROMPT_PARAMETERS = Set.of("prompt", "text", "ttsText", "lyrics", "preview_text");

    private final IAiModelConfigService modelConfigurations;
    private final HeartGatewayHttpClient heartClient;
    private final HeartGatewayProperties heartProperties;

    public ConfigTestResult test(RightHandAiModel model, String capabilityCode) {
        long started = System.nanoTime();
        String type = StrUtil.trimToEmpty(model.getModelType()).toLowerCase(Locale.ROOT);
        if (!TESTABLE_TYPES.contains(type)) {
            return ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "1"));
        }
        ConfigTestResult result;
        try {
            result = run(model, type, capabilityCode);
        } catch (RuntimeException failure) {
            log.warn(
                    "Heart admin model test failed, modelId={}, errorType={}",
                    model.getId(),
                    failure.getClass().getSimpleName());
            result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "6", failure.getMessage()));
        }
        result.setElapsedMs((System.nanoTime() - started) / 1_000_000L);
        return result;
    }

    private ConfigTestResult run(RightHandAiModel model, String type, String requestedCapability) {
        AiModelConfigVo config = modelConfigurations.selectForAdminTest(model.getId(), requestedCapability);
        if (config == null || StrUtil.isBlank(config.getHeartRouteKey())) {
            return ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "2"));
        }
        ModelCapabilityDefinition definition = config.getResolvedDefinition();
        if (definition == null) {
            return ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "2"));
        }
        String prompt = promptFor(type);
        Map<String, Object> parameters = new LinkedHashMap<>();
        boolean hasPromptParameter = false;
        List<String> requiredInputs = new ArrayList<>();
        for (ModelParameter parameter :
                definition.getParameters() == null ? List.<ModelParameter>of() : definition.getParameters()) {
            String name = StrUtil.trimToEmpty(parameter.getName());
            if (PROMPT_PARAMETERS.contains(name)) {
                parameters.put(name, prompt);
                hasPromptParameter = true;
            } else if (Boolean.TRUE.equals(parameter.getRequired())) {
                requiredInputs.add(String.valueOf(name));
            }
        }
        if (!requiredInputs.isEmpty()) {
            ConfigTestResult result =
                    ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "4", String.join(", ", requiredInputs)));
            result.setDetails("capability=" + definition.getCode() + ", generateMode=" + definition.getGenerateMode());
            result.setProvider(config.getProviderCode());
            return result;
        }
        if (!hasPromptParameter) {
            ConfigTestResult result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "3"));
            result.setDetails("capability=" + definition.getCode() + ", generateMode=" + definition.getGenerateMode());
            result.setProvider(config.getProviderCode());
            return result;
        }

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenant_id", StrUtil.blankToDefault(heartProperties.getTenantId(), "right-hand"));
        payload.put("user_id", "0");
        payload.put("raw_prompt", prompt);
        payload.put("product", productFor(type));
        payload.put("model", config.getRealModelCode());
        payload.put("route_key", config.getHeartRouteKey());
        payload.put("parameters", parameters);
        payload.put("capability_code", definition.getCode());
        if (StrUtil.isNotBlank(config.getBindingCode())) payload.put("binding_code", config.getBindingCode());
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("right_hand_media_type", type.toUpperCase(Locale.ROOT));
        options.put("right_hand_model_code", config.getModelCode());
        options.put("right_hand_protocol", config.getProtocol());
        options.put("right_hand_api_suffix", config.getApiSuffix());
        options.put("right_hand_api_version", config.getApiVersion());
        payload.put("options", options);

        HeartGatewayHttpClient.GenerationTestResponse response = heartClient.createGenerationTaskForTest(
                payload, "right-hand-admin-test-" + model.getId() + "-" + System.nanoTime());
        return interpret(config, type, definition, response);
    }

    private static ConfigTestResult interpret(
            AiModelConfigVo config,
            String type,
            ModelCapabilityDefinition definition,
            HeartGatewayHttpClient.GenerationTestResponse response) {
        int http = response.statusCode();
        JsonNode root = response.body();
        if (root == null) {
            ConfigTestResult result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "7", http));
            result.setProvider(config.getProviderCode());
            return result;
        }
        JsonNode error = root.get("error");
        if (http < 200 || http >= 300 || (error != null && !error.isNull())) {
            String code = error == null ? "" : error.path("code").asText("");
            String message = error == null ? "" : error.path("message").asText("");
            String header = StrUtil.isBlank(code) ? message : code + ": " + message;
            ConfigTestResult result = ConfigTestResult.fail(
                    Messages.get("error." + KEY_PREFIX + "5", header.isBlank() ? String.valueOf(http) : header));
            String details = "HTTP " + http + " | route_key=" + config.getHeartRouteKey() + " | capability="
                    + definition.getCode();
            if (error != null) {
                String attempt = matchingAttempt(error, config);
                if (StrUtil.isNotBlank(attempt)) details += "\nHeart routing attempt: " + attempt;
                String redacted = redactError(error, config);
                if (StrUtil.isNotBlank(redacted)) details += "\n" + redacted;
            }
            result.setDetails(limit(details, 8000));
            result.setProvider(config.getProviderCode());
            return result;
        }
        String status = root.path("status").asText("");
        if (!status.startsWith("succeeded")) {
            ConfigTestResult result = ConfigTestResult.fail(Messages.get("error." + KEY_PREFIX + "8", status));
            result.setDetails(limit("route_key=" + config.getHeartRouteKey() + "\n" + root, 8000));
            result.setProvider(config.getProviderCode());
            return result;
        }
        ConfigTestResult result =
                ConfigTestResult.ok(Messages.get("message." + KEY_PREFIX + "1", config.getHeartRouteKey()));
        result.setProvider(config.getProviderCode());
        result.setDetails("Heart status=" + status + ", route_key=" + config.getHeartRouteKey() + ", capability="
                + definition.getCode());
        JsonNode content = root.path("result").path("content");
        if (content.isTextual()) result.setOutputText(limit(content.asText(), 2000));
        if ("image".equals(type) || "video".equals(type)) result.setMediaType(type);
        return result;
    }

    private static String matchingAttempt(JsonNode error, AiModelConfigVo config) {
        JsonNode attempts = error.path("details").path("routing").path("attempts");
        if (!attempts.isArray()) return "";
        for (JsonNode attempt : attempts) {
            if (config.getHeartRouteKey().equals(attempt.path("key").asText())) {
                return limit(attempt.toString(), 2500);
            }
        }
        return "";
    }

    private static String redactError(JsonNode error, AiModelConfigVo config) {
        String detailsText = error.path("details").asText("");
        if (StrUtil.isBlank(detailsText)) detailsText = error.path("details").toString();
        if (StrUtil.isBlank(detailsText) || detailsText.equals("null")) return "";
        if (StrUtil.isNotBlank(config.getApiKey())) detailsText = detailsText.replace(config.getApiKey(), "***");
        return limit("Heart error: " + detailsText, 4000);
    }

    private static String productFor(String type) {
        return switch (type) {
            case "image" -> "tokenhub.image";
            case "video" -> "tokenhub.video";
            case "audio" -> "tokenhub.audio";
            default -> "tokenhub.text";
        };
    }

    private static String promptFor(String type) {
        return switch (type) {
            case "image" -> "A small blue circle on a plain white background.";
            case "video" -> "一个蓝色小球在纯白背景上缓慢移动，镜头固定。";
            default -> "你好，这是一次简短的中文语音测试。";
        };
    }

    private static String limit(String text, int max) {
        return text == null || text.length() <= max ? text : text.substring(0, max) + "…";
    }
}
