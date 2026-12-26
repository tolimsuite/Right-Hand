package cn.tolim.righthand.application.core.heart;

import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONObject;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

/**
 * RightHand's bridge to Heart's full AI orchestration.
 *
 * <p>Heart receives the raw user request and performs prompt enhancement,
 * memory recall, harness selection, model routing, quality gates and response
 * post-processing. RightHand keeps business billing, assets and task state.
 */
@Service
@RequiredArgsConstructor
public class HeartOrchestrationService {

    private static final Pattern HTTP_URL = Pattern.compile("https?://[^\\s\"']+");

    private final HeartGatewayProperties properties;
    private final HeartGatewayHttpClient httpClient;
    private final HeartModelRouteService heartModelRoutes;

    public ProviderSubmitResult submit(RightHandMediaTask task, AiModelConfigVo modelConfig) {
        if (task == null || modelConfig == null)
            throw new ServiceException(Messages.get("error.application_core.heart.heart_orchestration_service.1"), 400);
        if (!ModelInvocationModes.isHeart(modelConfig.getInvocationMode())) {
            throw new ServiceException(Messages.get("error.application_core.heart.heart_orchestration_service.2"), 400);
        }
        heartModelRoutes.requireActiveRoute(modelConfig.getHeartRouteKey());
        Map<String, Object> payload = buildPayload(task, modelConfig);
        if (usesHeartAsyncProgress(task)) {
            payload.put("async_mode", true);
            HeartGatewayHttpClient.AcceptedGenerationTask accepted =
                    httpClient.acceptGenerationTask(payload, "right-hand-" + task.getId());
            if (accepted == null) {
                // Heart did not enable its durable engine. Preserve the previous synchronous behavior.
                payload.remove("async_mode");
            } else {
                // HTTP 202 is an acceptance, never a finished generation result. The durable poller
                // owns progress and terminal write-back from here.
                return ProviderSubmitResult.builder()
                        .providerTaskId(accepted.heartTaskId())
                        .rawResponse(accepted.body().toString())
                        .submissionHttpStatus(202)
                        .build();
            }
        }
        JsonNode response = httpClient.createGenerationTask(payload, "right-hand-" + task.getId());
        return mapResponse(task, response);
    }

    private boolean usesHeartAsyncProgress(RightHandMediaTask task) {
        if (!properties.isAsyncProgressEnabled()) return false;
        if (!"canvas_node".equals(task.getBizTaskType())) return false;
        String mediaType = StrUtil.blankToDefault(task.getMediaType(), "").toUpperCase();
        return List.of("IMAGE", "VIDEO", "AUDIO").contains(mediaType);
    }

    private Map<String, Object> buildPayload(RightHandMediaTask task, AiModelConfigVo config) {
        JSONObject request = JSONUtil.parseObj(StrUtil.blankToDefault(task.getRequestJson(), "{}"));
        String mediaType = StrUtil.blankToDefault(task.getMediaType(), "TEXT").toUpperCase();
        String rawPrompt = rawPrompt(request, mediaType, task);
        // Audio capabilities such as dubbing may have no natural-language prompt field at all.
        // Heart still requires a non-blank orchestration prompt; model parameters are forwarded separately.
        if (StrUtil.isBlank(rawPrompt) && "AUDIO".equals(mediaType)) rawPrompt = "音频生成";
        if (StrUtil.isBlank(rawPrompt))
            throw new ServiceException(Messages.get("error.application_core.heart.heart_orchestration_service.3"), 400);

        Map<String, Object> payload = new LinkedHashMap<>();
        payload.put("tenant_id", StrUtil.blankToDefault(properties.getTenantId(), "right-hand"));
        payload.put("user_id", task.getUserId() == null ? "0" : String.valueOf(task.getUserId()));
        if (task.getProjectId() != null) payload.put("project_id", String.valueOf(task.getProjectId()));
        payload.put("raw_prompt", rawPrompt);
        payload.put("product", productFor(mediaType));
        payload.put("model", config.getRealModelCode());
        payload.put("route_key", config.getHeartRouteKey());
        if ("VIDEO".equals(mediaType)) {
            Integer seconds = request.getInt("durationSeconds");
            if (seconds != null && seconds > 0) payload.put("duration_ms", seconds * 1000);
            String aspectRatio = request.getStr("aspectRatio");
            if (StrUtil.isNotBlank(aspectRatio)) payload.put("aspect_ratio", aspectRatio);
            Boolean audio = request.getBool("audio");
            if (audio != null) {
                Map<String, Object> audioOptions = new LinkedHashMap<>();
                audioOptions.put("enabled", audio);
                payload.put("audio", audioOptions);
            }
        }
        payload.put("parameters", request);
        if (StrUtil.isNotBlank(config.getCapabilityCode())) payload.put("capability_code", config.getCapabilityCode());
        if (StrUtil.isNotBlank(config.getBindingCode())) payload.put("binding_code", config.getBindingCode());
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("right_hand_media_type", mediaType);
        options.put("right_hand_task_id", task.getId());
        options.put("right_hand_model_code", config.getModelCode());
        options.put("right_hand_protocol", config.getProtocol());
        options.put("right_hand_api_suffix", config.getApiSuffix());
        options.put("right_hand_api_version", config.getApiVersion());
        payload.put("options", options);
        return payload;
    }

    private static String rawPrompt(JSONObject request, String mediaType, RightHandMediaTask task) {
        if ("AUDIO".equals(mediaType)) {
            String text = request.getStr("ttsText");
            if (StrUtil.isNotBlank(text)) return text;
            // Raw Heart audio schema keeps the prompt under options (text / ttsText / prompt / lyrics).
            JSONObject options = request.getJSONObject("options");
            if (options != null) {
                for (String field : List.of("text", "ttsText", "prompt", "preview_text", "lyrics")) {
                    String value = options.getStr(field);
                    if (StrUtil.isNotBlank(value)) return value;
                }
            }
        }
        String prompt = request.getStr("prompt");
        if (StrUtil.isNotBlank(prompt)) return prompt;
        if ("TEXT".equals(mediaType)) {
            JSONArray messages = request.getJSONArray("messages");
            if (messages != null) {
                for (int i = messages.size() - 1; i >= 0; i--) {
                    JSONObject message = messages.getJSONObject(i);
                    if (message == null) continue;
                    if (!"user".equalsIgnoreCase(message.getStr("role"))) continue;
                    String content = message.getStr("content");
                    if (StrUtil.isNotBlank(content)) return content;
                }
            }
        }
        return task.getPrompt();
    }

    private static String productFor(String mediaType) {
        return switch (mediaType) {
            case "TEXT" -> "tokenhub.text";
            case "IMAGE" -> "tokenhub.image";
            case "VIDEO" -> "tokenhub.video";
            case "AUDIO" -> "tokenhub.audio";
            default -> "tokenhub.video";
        };
    }

    private ProviderSubmitResult mapResponse(RightHandMediaTask task, JsonNode root) {
        String status = root.path("status").asText("");
        JsonNode result = root.path("result");
        String content = result.path("content").asText("");
        String artifactUri = result.path("artifact_uri").asText("");
        String taskId = root.path("task_id").asText("");
        boolean succeeded = status.startsWith("succeeded");
        if (!succeeded) {
            return ProviderSubmitResult.builder()
                    .rawResponse(root.toString())
                    .providerTaskId(null)
                    .submissionHttpStatus(200)
                    .build();
        }
        List<String> urls = urls(content, artifactUri);
        ProviderSubmitResult.ProviderSubmitResultBuilder builder = ProviderSubmitResult.builder()
                .providerTaskId(taskId)
                .rawResponse(root.toString())
                .submissionHttpStatus(200);
        if ("TEXT".equalsIgnoreCase(task.getMediaType())) {
            builder.directText(content);
        } else if (!urls.isEmpty()) {
            builder.directUrl(urls.get(0)).resultUrls(urls).resultCount(urls.size());
        } else if (StrUtil.isNotBlank(content)) {
            builder.directText(content);
        }
        return builder.build();
    }

    private static List<String> urls(String content, String artifactUri) {
        List<String> urls = new ArrayList<>();
        if (StrUtil.isNotBlank(artifactUri) && HTTP_URL.matcher(artifactUri).matches()) urls.add(artifactUri);
        if (StrUtil.isNotBlank(content)) {
            Matcher matcher = HTTP_URL.matcher(content);
            while (matcher.find()) {
                String url = matcher.group();
                if (!urls.contains(url)) urls.add(url);
            }
        }
        return urls;
    }
}
