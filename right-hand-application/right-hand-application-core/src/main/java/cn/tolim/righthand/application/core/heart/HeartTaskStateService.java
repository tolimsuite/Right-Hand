package cn.tolim.righthand.application.core.heart;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

/** Reads Heart's durable task state and translates it into the existing RightHand task result contract. */
@Slf4j
@Service
@RequiredArgsConstructor
public class HeartTaskStateService {
    private static final Pattern HTTP_URL = Pattern.compile("https?://[^\\s\"']+");

    private final HeartGatewayHttpClient httpClient;
    private final ObjectMapper objectMapper;

    public ProviderTaskResult query(RightHandMediaTask task) {
        if (task == null || StrUtil.isBlank(task.getProviderTaskId())) return null;
        try {
            return map(task, httpClient.getGenerationTask(task.getProviderTaskId()));
        } catch (ServiceException failure) {
            log.warn(
                    "Heart task status query failed, taskId={}, heartTaskId={}, reason={}",
                    task.getId(),
                    task.getProviderTaskId(),
                    failure.getMessage());
            return ProviderTaskResult.builder()
                    .status(MediaTaskStatus.PROCESSING.name())
                    .providerStatus("HEART_QUERY_UNAVAILABLE")
                    .querySuccessful(false)
                    .terminalConfirmed(false)
                    .errorMessage(failure.getMessage())
                    .build();
        }
    }

    ProviderTaskResult map(RightHandMediaTask task, JsonNode root) {
        String heartStatus = root.path("status").asText("").trim().toLowerCase(Locale.ROOT);
        String normalized = heartStatus.replace('-', '_');
        if (List.of("queued", "pending", "running", "polling").contains(normalized)) {
            return ProviderTaskResult.builder()
                    .status(MediaTaskStatus.PROCESSING.name())
                    .providerStatus(
                            "running".equals(normalized) || "polling".equals(normalized) ? "running" : normalized)
                    .querySuccessful(true)
                    .terminalConfirmed(false)
                    .rawResponse(root.toString())
                    .build();
        }
        if (List.of("success", "succeeded", "succeeded_with_suspect", "success_with_suspect", "partial")
                .contains(normalized)) {
            ProviderTaskResult succeeded = succeeded(task, root, heartStatus);
            if (succeeded != null) return succeeded;
            return failed(root, heartStatus, "heart_task_empty_result");
        }
        if (List.of("canceled", "cancelled").contains(normalized)) {
            TaskErrorResult error = TaskErrorResult.of(TaskErrorCode.TASK_INTERRUPTED, "heart_task_canceled");
            return ProviderTaskResult.builder()
                    .status(MediaTaskStatus.CANCELLED.name())
                    .providerStatus("canceled")
                    .querySuccessful(true)
                    .terminalConfirmed(true)
                    .taskError(error)
                    .errorMessage(error.getUserMessage())
                    .rawResponse(root.toString())
                    .build();
        }
        if (List.of("failed", "timeout", "timed_out", "error").contains(normalized)) {
            return failed(root, normalized, "timeout".equals(normalized) ? "task_timeout" : null);
        }
        return ProviderTaskResult.builder()
                .status(MediaTaskStatus.PROCESSING.name())
                .providerStatus(heartStatus)
                .querySuccessful(true)
                .terminalConfirmed(false)
                .rawResponse(root.toString())
                .build();
    }

    private ProviderTaskResult succeeded(RightHandMediaTask task, JsonNode root, String heartStatus) {
        JsonNode payload = objectNode(root.get("output"));
        if (payload == null) payload = objectNode(root.get("result"));
        if (payload == null) payload = root;
        JsonNode result = payload.path("result");
        if (!result.isObject()) result = payload;
        String content = result.path("content").asText("");
        String artifactUri = result.path("artifact_uri").asText("");
        List<String> urls = urls(content, artifactUri);
        String text = StrUtil.isBlank(content) ? null : content;
        if (!List.of("TEXT", "AUDIO")
                .contains(StrUtil.blankToDefault(task.getMediaType(), "").toUpperCase())) {
            text = null;
        }
        if (urls.isEmpty() && text == null) return null;
        ProviderTaskResult.ProviderTaskResultBuilder builder = ProviderTaskResult.builder()
                .status(MediaTaskStatus.SUCCEEDED.name())
                .providerStatus(heartStatus)
                .querySuccessful(true)
                .terminalConfirmed(true)
                .rawResponse(root.toString())
                .resultText(text);
        if (!urls.isEmpty()) {
            builder.resultUrl(urls.get(0)).resultUrls(urls).resultCount(urls.size());
        }
        JsonNode usage = payload.path("usage");
        if (usage.isObject() && !usage.isEmpty()) {
            Map<String, Object> values = new LinkedHashMap<>();
            usage.fields().forEachRemaining(entry -> {
                JsonNode value = entry.getValue();
                if (value.isNumber()) values.put(entry.getKey(), value.numberValue());
                else if (value.isTextual()) values.put(entry.getKey(), value.asText());
                else if (value.isBoolean()) values.put(entry.getKey(), value.asBoolean());
            });
            if (!values.isEmpty()) builder.usage(values);
        }
        return builder.build();
    }

    private ProviderTaskResult failed(JsonNode root, String heartStatus, String forcedCode) {
        String code = forcedCode;
        String message = textOrNull(root.get("error"));
        JsonNode errorEnvelope = objectNode(root.get("error"));
        if (errorEnvelope != null) {
            if (errorEnvelope.path("error").isObject()) errorEnvelope = errorEnvelope.path("error");
            code = firstText(code, errorEnvelope, "code", "failure_mode");
            message = firstText(message, errorEnvelope, "message", "raw_message");
        }
        JsonNode output = objectNode(root.get("output"));
        if (output != null) {
            JsonNode detail = output.path("failure_detail");
            if (detail.isObject()) {
                if (detail.path("error").isObject()) detail = detail.path("error");
                code = firstText(code, detail, "code", "failure_mode");
                message = firstText(message, detail, "message", "raw_message");
            }
            JsonNode outputError = objectNode(output.get("error"));
            if (outputError != null) {
                if (outputError.path("error").isObject()) outputError = outputError.path("error");
                code = firstText(code, outputError, "code", "failure_mode");
                message = firstText(message, outputError, "message", "raw_message");
            } else if (StrUtil.isBlank(message)) {
                message = textOrNull(output.get("error"));
            }
        }
        TaskErrorCode taskErrorCode = mapErrorCode(code, heartStatus);
        TaskErrorResult error = TaskErrorResult.of(taskErrorCode, StrUtil.blankToDefault(message, code));
        return ProviderTaskResult.builder()
                .status(MediaTaskStatus.FAILED.name())
                .providerStatus(heartStatus)
                .querySuccessful(true)
                .terminalConfirmed(true)
                .taskError(error)
                .errorMessage(error.getUserMessage())
                .rawErrorMessage(StrUtil.blankToDefault(message, code))
                .rawResponse(root.toString())
                .build();
    }

    static TaskErrorCode mapErrorCode(String code, String heartStatus) {
        String normalized = StrUtil.blankToDefault(code, "").trim().toLowerCase(Locale.ROOT);
        return switch (normalized) {
            case "provider_timeout", "task_timeout", "generation_timeout", "timed_out" ->
                TaskErrorCode.UPSTREAM_TIMEOUT;
            case "provider_job_failed", "provider_http_error", "provider_unavailable" ->
                TaskErrorCode.UPSTREAM_SERVER_ERROR;
            case "provider_auth_error" -> TaskErrorCode.UPSTREAM_AUTH_INVALID;
            case "provider_rate_limited" -> TaskErrorCode.UPSTREAM_RATE_LIMITED;
            default -> "timeout".equals(heartStatus) ? TaskErrorCode.UPSTREAM_TIMEOUT : TaskErrorCode.TASK_INTERRUPTED;
        };
    }

    private JsonNode objectNode(JsonNode node) {
        if (node == null || node.isNull() || node.isMissingNode()) return null;
        if (node.isObject()) return node;
        if (!node.isTextual()) return null;
        String text = node.asText();
        if (StrUtil.isBlank(text) || !text.stripLeading().startsWith("{")) return null;
        try {
            JsonNode parsed = objectMapper.readTree(text);
            return parsed != null && parsed.isObject() ? parsed : null;
        } catch (JsonProcessingException invalid) {
            return null;
        }
    }

    private static String textOrNull(JsonNode node) {
        return node != null && node.isTextual() && StrUtil.isNotBlank(node.asText()) ? node.asText() : null;
    }

    private static String firstText(String current, JsonNode object, String... fields) {
        if (StrUtil.isNotBlank(current) || object == null || !object.isObject()) return current;
        for (String field : fields) {
            JsonNode value = object.path(field);
            if (value.isTextual() && StrUtil.isNotBlank(value.asText())) return value.asText();
        }
        return current;
    }

    private static List<String> urls(String content, String artifactUri) {
        LinkedHashSet<String> urls = new LinkedHashSet<>();
        if (StrUtil.isNotBlank(artifactUri)
                && HTTP_URL.matcher(artifactUri.trim()).matches()) {
            urls.add(artifactUri.trim());
        }
        if (StrUtil.isNotBlank(content)) {
            Matcher matcher = HTTP_URL.matcher(content);
            while (matcher.find()) urls.add(matcher.group());
        }
        return new ArrayList<>(urls);
    }
}
