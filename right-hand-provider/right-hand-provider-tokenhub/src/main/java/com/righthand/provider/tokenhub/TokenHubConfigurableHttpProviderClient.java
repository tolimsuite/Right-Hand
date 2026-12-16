package com.righthand.provider.tokenhub;

import com.righthand.provider.core.image.ImageProviderClient;
import com.righthand.provider.core.image.ImageProviderException;
import com.righthand.provider.core.image.ImageProviderRequest;
import com.righthand.provider.core.image.ImageProviderResult;
import com.righthand.provider.core.media.MediaProviderClient;
import com.righthand.provider.core.media.MediaProviderException;
import com.righthand.provider.core.media.MediaProviderRequest;
import com.righthand.provider.core.media.MediaProviderResult;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Set;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

/**
 * Config-driven TokenHub HTTP adapter. The per-model wire protocol is described in the model
 * protocol binding definition JSON; no Java client is needed for each TokenHub model guide.
 */
@Component
public class TokenHubConfigurableHttpProviderClient implements ImageProviderClient, MediaProviderClient {
    public static final String PROTOCOL = "tokenhub-configurable-http";
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final Pattern PLACEHOLDER = Pattern.compile("\\$\\{([^{}]+)}");
    private static final Set<String> DEFAULT_SUCCESS_STATUSES = Set.of("completed", "succeeded", "success");
    private static final Set<String> DEFAULT_FAILURE_STATUSES = Set.of("failed", "failure", "canceled", "cancelled", "error");

    private final TokenHubMediaHttpSupport httpSupport;
    private final long pollIntervalMs;
    private final long pollTimeoutMs;

    public TokenHubConfigurableHttpProviderClient(
            @Value("${right-hand.provider.tokenhub.media-connect-timeout-ms:10000}") long connectTimeoutMs,
            @Value("${right-hand.provider.tokenhub.media-read-timeout-ms:600000}") long readTimeoutMs,
            @Value("${right-hand.provider.tokenhub.media-poll-interval-ms:5000}") long pollIntervalMs,
            @Value("${right-hand.provider.tokenhub.media-poll-timeout-ms:600000}") long pollTimeoutMs) {
        this.httpSupport = new TokenHubMediaHttpSupport(connectTimeoutMs, readTimeoutMs);
        this.pollIntervalMs = pollIntervalMs;
        this.pollTimeoutMs = pollTimeoutMs;
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public ImageProviderResult generate(ImageProviderRequest request) {
        Map<String, Object> context = commonContext(
                request.providerCode(), request.modelCode(), request.prompt(), request.size());
        context.put("capability", "IMAGE");
        context.put("operation", request.operation());
        context.put("referenceImages", request.referenceImages());
        context.put("referenceVideos", List.of());
        context.put("referenceAudios", List.of());
        context.put("parameters", request.parameters());
        Outcome outcome = executeDefinition(request.protocolDefinitionJson(), request.baseUrl(),
                request.apiKey(), context, FailureFamily.IMAGE);
        return new ImageProviderResult(outcome.url(), outcome.metadata());
    }

    @Override
    public MediaProviderResult generate(MediaProviderRequest request) {
        Map<String, Object> context = commonContext(
                request.providerCode(), request.modelCode(), request.prompt(), request.size());
        context.put("capability", request.capability());
        Object operation = request.parameters().get("operation");
        context.put("operation", operation instanceof String text && StringUtils.hasText(text)
                ? text.trim() : "generate");
        context.put("referenceImages", request.referenceImages());
        context.put("referenceVideos", request.referenceVideos());
        context.put("referenceAudios", request.referenceAudios());
        context.put("parameters", request.parameters());
        Outcome outcome = executeDefinition(request.protocolDefinitionJson(), request.baseUrl(),
                request.apiKey(), context, FailureFamily.MEDIA);
        return new MediaProviderResult(outcome.url(), null, outcome.metadata());
    }

    private static Map<String, Object> commonContext(
            String providerCode, String modelCode, String prompt, String size) {
        Map<String, Object> context = new LinkedHashMap<>();
        context.put("providerCode", providerCode);
        context.put("model", modelCode);
        context.put("prompt", prompt);
        context.put("size", size);
        return context;
    }

    private enum FailureFamily { IMAGE, MEDIA }

    private record Outcome(String url, Map<String, Object> metadata) {
    }

    private static TokenHubMediaHttpSupport.FailureFactory failureFactory(FailureFamily family) {
        return (code, message, cause, retryable) -> switch (family) {
            case IMAGE -> new ImageProviderException(code, message, cause, retryable);
            case MEDIA -> new MediaProviderException(code, message, cause, retryable);
        };
    }

    private Outcome executeDefinition(
            String definitionJson,
            String baseUrl,
            String apiKey,
            Map<String, Object> context,
            FailureFamily family) {
        TokenHubMediaHttpSupport.FailureFactory failure = failureFactory(family);
        if (!StringUtils.hasText(definitionJson)) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding definition is required.", null, false);
        }
        JsonNode definition;
        try {
            definition = OBJECT_MAPPER.readTree(definitionJson);
        } catch (JacksonException exception) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding definition is not valid JSON.", exception, false);
        }
        if (definition == null || !definition.isObject()) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding definition must be a JSON object.", null, false);
        }
        Operation operation = selectOperation(definition, context, failure);
        Map<String, Object> scope = new LinkedHashMap<>(context);
        Object renderedBody = render(operation.node().get("body"), scope);
        if (!(renderedBody instanceof Map<?, ?>)) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding has no request body template.", null, false);
        }
        JsonNode task = firstObject(operation.node(), "task", definition);
        if (task == null) {
            task = OBJECT_MAPPER.createObjectNode();
        }
        JsonNode submitted = httpSupport.postJson(
                httpSupport.endpoint(baseUrl, stringField(operation.node(), "path"), failure),
                apiKey, renderedBody, failure);
        TokenHubMediaHttpSupport.throwIfErrorEnvelope(submitted, apiKey, failure);
        Map<String, Object> metadata = metadata(definition, submitted);

        String taskId = textAt(submitted, stringField(task, "idPath", "id"));
        if (taskId == null) {
            taskId = textAt(submitted, "task_id", "data.task_id");
        }
        if (taskId != null) {
            metadata.put("taskId", taskId);
        }
        List<String> directUrls = resultUrls(submitted, task);
        String status = textAt(submitted, stringField(task, "statusPath", "status"));
        if (status != null && matchesAny(status, arrayField(task, "failureStatuses", DEFAULT_FAILURE_STATUSES))) {
            throw taskFailure(submitted, task, family, status, taskId);
        }
        if (!directUrls.isEmpty()) {
            return new Outcome(directUrls.getFirst(), metadata);
        }
        if (taskId == null) {
            throw failure.create(TokenHubMediaHttpSupportCode.INVALID_RESPONSE,
                    "TokenHub response contained neither a result URL nor a task id.", null, false);
        }
        String queryPath = stringField(task, "queryPath");
        if (!StringUtils.hasText(queryPath)) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding has no queryPath.", null, false);
        }
        long interval = longField(task, "pollIntervalMs", pollIntervalMs);
        long timeout = longField(task, "pollTimeoutMs", pollTimeoutMs);
        long deadline = System.nanoTime() + Duration.ofMillis(timeout).toNanos();
        while (true) {
            JsonNode result = httpSupport.getJson(
                    httpSupport.endpoint(baseUrl, queryPath.replace("{taskId}", encode(taskId)), failure),
                    apiKey, failure);
            String resultStatus = textAt(result, stringField(task, "statusPath", "status"));
            if (resultStatus != null
                    && matchesAny(resultStatus, arrayField(task, "failureStatuses", DEFAULT_FAILURE_STATUSES))) {
                throw taskFailure(result, task, family, resultStatus, taskId);
            }
            TokenHubMediaHttpSupport.throwIfErrorEnvelope(result, apiKey, failure);
            metadata = mergeMetadata(metadata, metadata(definition, result));
            if (resultStatus == null || matchesAny(resultStatus,
                    arrayField(task, "successStatuses", DEFAULT_SUCCESS_STATUSES))) {
                List<String> urls = resultUrls(result, task);
                if (!urls.isEmpty()) {
                    return new Outcome(urls.getFirst(), metadata);
                }
                if (resultStatus != null) {
                    throw failure.create(TokenHubMediaHttpSupportCode.INVALID_RESPONSE,
                            "TokenHub completed task had no result URL.", null, false);
                }
            }
            long remaining = deadline - System.nanoTime();
            if (remaining <= 0) {
                throw failure.create(TokenHubMediaHttpSupportCode.TASK_TIMEOUT,
                        "TokenHub task did not complete within " + timeout + " ms (taskId "
                                + TokenHubMediaHttpSupport.safeField(taskId, 128) + ").",
                        null, false);
            }
            try {
                Thread.sleep(Math.min(interval, Math.max(1, TimeUnitMillis.ofNanos(remaining))));
            } catch (InterruptedException exception) {
                Thread.currentThread().interrupt();
                throw failure.create(TokenHubMediaHttpSupportCode.TASK_POLL_INTERRUPTED,
                        "TokenHub task polling was interrupted.", exception, false);
            }
        }
    }

    private static final class TimeUnitMillis {
        static long ofNanos(long nanos) {
            return Math.max(1, nanos / 1_000_000);
        }
    }

    private static final class TokenHubMediaHttpSupportCode {
        static final String INVALID_RESPONSE = TokenHubMediaHttpSupport.INVALID_RESPONSE;
        static final String TASK_TIMEOUT = TokenHubMediaHttpSupport.TASK_TIMEOUT;
        static final String TASK_POLL_INTERRUPTED = TokenHubMediaHttpSupport.TASK_POLL_INTERRUPTED;
    }

    private record Operation(JsonNode node, String name) {
    }

    private Operation selectOperation(
            JsonNode definition,
            Map<String, Object> context,
            TokenHubMediaHttpSupport.FailureFactory failure) {
        JsonNode operations = definition.get("operations");
        if (operations == null || !operations.isObject() || operations.isEmpty()) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding has no operations.", null, false);
        }
        String requested = context.get("operation") instanceof String text ? text : null;
        String defaultOperation = stringField(definition, "defaultOperation");
        if (!StringUtils.hasText(requested)) {
            requested = StringUtils.hasText(defaultOperation) ? defaultOperation
                    : (operations.size() == 1 ? operations.properties().iterator().next().getKey() : "generate");
        }
        JsonNode node = operations.get(requested);
        if (node == null && StringUtils.hasText(defaultOperation)) {
            node = operations.get(defaultOperation);
        }
        if (node == null) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub model protocol binding has no operation " + requested + ".", null, false);
        }
        if (!node.isObject() || !StringUtils.hasText(stringField(node, "path"))) {
            throw failure.create(TokenHubErrorMapper.INVALID_REQUEST,
                    "TokenHub operation definition must contain a path.", null, false);
        }
        return new Operation(node, requested);
    }

    private RuntimeException taskFailure(
            JsonNode root,
            JsonNode task,
            FailureFamily family,
            String status,
            String taskId) {
        TokenHubMediaHttpSupport.FailureFactory failure = failureFactory(family);
        String code = firstText(root, arrayField(task, "errorCodePaths", List.of("error.code", "code")));
        String detail = firstText(root, arrayField(task, "errorMessagePaths",
                List.of("error.message", "message", "error")));
        StringBuilder message = new StringBuilder("TokenHub task failed (status ")
                .append(TokenHubMediaHttpSupport.safeField(status, 64));
        if (taskId != null) {
            message.append(", taskId ").append(TokenHubMediaHttpSupport.safeField(taskId, 128));
        }
        if (StringUtils.hasText(code)) {
            message.append(", code ").append(TokenHubMediaHttpSupport.safeField(code, 64));
        }
        message.append(')');
        if (StringUtils.hasText(detail)) {
            message.append(": ").append(TokenHubMediaHttpSupport.safeDetail(detail));
        }
        return failure.create(TokenHubMediaHttpSupport.TASK_FAILED,
                message.toString(), null, false);
    }

    private static Map<String, Object> metadata(JsonNode definition, JsonNode root) {
        Map<String, Object> metadata = new LinkedHashMap<>();
        JsonNode paths = definition.get("metadataPaths");
        if (paths != null && paths.isObject()) {
            for (Map.Entry<String, JsonNode> entry : paths.properties()) {
                if (entry.getValue().isTextual()) {
                    List<JsonNode> values = readPath(root, entry.getValue().stringValue());
                    if (!values.isEmpty()) {
                        Object value = values.size() == 1
                                ? TokenHubMediaHttpSupport.plainValue(values.getFirst())
                                : values.stream().map(TokenHubMediaHttpSupport::plainValue).toList();
                        if (value != null) {
                            metadata.put(entry.getKey(), value);
                        }
                    }
                }
            }
        }
        String requestId = textAt(root, "request_id", "requestId");
        if (requestId != null) {
            metadata.putIfAbsent("requestId", requestId);
        }
        return metadata;
    }

    private static Map<String, Object> mergeMetadata(Map<String, Object> base, Map<String, Object> extra) {
        Map<String, Object> merged = new LinkedHashMap<>(base);
        merged.putAll(extra);
        return merged;
    }

    private static List<String> resultUrls(JsonNode root, JsonNode task) {
        List<String> result = new ArrayList<>();
        JsonNode paths = task.get("resultUrlPaths");
        if (paths == null || !paths.isArray()) {
            paths = arrayField(task, "resultUrlPaths", List.of("url"));
        }
        for (JsonNode path : paths) {
            if (!path.isTextual()) {
                continue;
            }
            for (String value : textsAt(root, path.stringValue())) {
                if (StringUtils.hasText(value) && !result.contains(value)) {
                    result.add(value.trim());
                }
            }
        }
        return result;
    }

    private static String firstText(JsonNode root, JsonNode paths) {
        if (paths == null) {
            return null;
        }
        if (paths.isTextual()) {
            return textAt(root, paths.stringValue());
        }
        if (paths.isArray()) {
            for (JsonNode path : paths) {
                if (path.isTextual()) {
                    String value = textAt(root, path.stringValue());
                    if (value != null) {
                        return value;
                    }
                }
            }
        }
        return null;
    }

    private static JsonNode arrayField(JsonNode node, String field, java.util.Collection<String> defaults) {
        JsonNode value = node == null ? null : node.get(field);
        if (value != null && value.isArray()) {
            return value;
        }
        var array = OBJECT_MAPPER.createArrayNode();
        defaults.forEach(array::add);
        return array;
    }

    private static boolean matchesAny(String value, JsonNode statuses) {
        for (JsonNode status : statuses) {
            if (status.isTextual() && value.equalsIgnoreCase(status.stringValue())) {
                return true;
            }
        }
        return false;
    }

    private static String stringField(JsonNode node, String field) {
        return stringField(node, field, null);
    }

    private static String stringField(JsonNode node, String field, String defaultValue) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isTextual() && StringUtils.hasText(value.stringValue())
                ? value.stringValue() : defaultValue;
    }

    private static long longField(JsonNode node, String field, long defaultValue) {
        JsonNode value = node == null ? null : node.get(field);
        return value != null && value.isNumber() ? value.longValue() : defaultValue;
    }

    private static JsonNode firstObject(JsonNode operation, String field, JsonNode fallback) {
        JsonNode value = operation.get(field);
        return value != null && value.isObject() ? value : fallback.get(field);
    }

    private static String encode(String value) {
        return URLEncoder.encode(value, StandardCharsets.UTF_8).replace("+", "%20");
    }

    private static List<String> textsAt(JsonNode root, String path) {
        List<String> result = new ArrayList<>();
        for (JsonNode node : readPath(root, path)) {
            if (node != null && node.isValueNode() && !node.isNull()) {
                result.add(node.asString());
            }
        }
        return result;
    }

    private static String textAt(JsonNode root, String... paths) {
        for (String path : paths) {
            List<String> values = textsAt(root, path);
            for (String value : values) {
                if (StringUtils.hasText(value)) {
                    return value;
                }
            }
        }
        return null;
    }

    private static List<JsonNode> readPath(JsonNode root, String path) {
        List<JsonNode> current = new ArrayList<>();
        current.add(root);
        if (!StringUtils.hasText(path)) {
            return current;
        }
        for (String segment : path.split("\\.")) {
            boolean expand = segment.endsWith("[]");
            String field = expand ? segment.substring(0, segment.length() - 2) : segment;
            Integer index = null;
            int bracket = field.indexOf('[');
            if (bracket >= 0 && field.endsWith("]")) {
                try {
                    index = Integer.parseInt(field.substring(bracket + 1, field.length() - 1));
                } catch (NumberFormatException ignored) {
                    return List.of();
                }
                field = field.substring(0, bracket);
            }
            List<JsonNode> next = new ArrayList<>();
            for (JsonNode node : current) {
                JsonNode value = node.isObject() ? node.get(field) : null;
                if (value == null) {
                    continue;
                }
                if (index != null) {
                    if (value.isArray() && index < value.size()) {
                        next.add(value.get(index));
                    }
                } else if (expand) {
                    if (value.isArray()) {
                        for (JsonNode element : value) {
                            if (!element.isNull()) {
                                next.add(element);
                            }
                        }
                    } else if (!value.isNull()) {
                        next.add(value);
                    }
                } else if (!value.isNull()) {
                    next.add(value);
                }
            }
            current = next;
        }
        return current;
    }

    private static Object render(JsonNode template, Map<String, Object> scope) {
        if (template == null || template.isNull()) {
            return null;
        }
        if (template.isObject()) {
            if (template.has("$each")) {
                JsonNode each = template.get("$each");
                JsonNode itemTemplate = template.get("$template");
                if (each == null || !each.isTextual() || itemTemplate == null) {
                    return null;
                }
                String as = stringField(template, "$as", "item");
                Object collection = resolve(each.stringValue(), scope);
                List<Object> items = new ArrayList<>();
                if (collection instanceof List<?> list) {
                    for (int i = 0; i < list.size(); i++) {
                        Map<String, Object> child = new LinkedHashMap<>(scope);
                        child.put(as, list.get(i));
                        child.put(as + "Index", i);
                        Object rendered = render(itemTemplate, child);
                        if (rendered != null) {
                            items.add(rendered);
                        }
                    }
                }
                return items;
            }
            Map<String, Object> rendered = new LinkedHashMap<>();
            for (Map.Entry<String, JsonNode> entry : template.properties()) {
                Object value = render(entry.getValue(), scope);
                if (value != null) {
                    rendered.put(entry.getKey(), value);
                }
            }
            return rendered;
        }
        if (template.isArray()) {
            List<Object> rendered = new ArrayList<>();
            for (JsonNode element : template) {
                Object value = render(element, scope);
                if (value != null) {
                    rendered.add(value);
                }
            }
            return rendered;
        }
        if (!template.isTextual()) {
            return TokenHubMediaHttpSupport.plainValue(template);
        }
        String text = template.stringValue();
        Matcher matcher = PLACEHOLDER.matcher(text);
        if (matcher.matches()) {
            return resolve(matcher.group(1), scope);
        }
        StringBuffer buffer = new StringBuffer();
        while (matcher.find()) {
            Object value = resolve(matcher.group(1), scope);
            matcher.appendReplacement(buffer, Matcher.quoteReplacement(value == null ? "" : String.valueOf(value)));
        }
        matcher.appendTail(buffer);
        return buffer.toString();
    }

    private static Object resolve(String expression, Map<String, Object> scope) {
        String path = expression.trim();
        String fallback = null;
        int colon = path.indexOf(':');
        if (colon >= 0) {
            fallback = path.substring(colon + 1).trim();
            path = path.substring(0, colon).trim();
        }
        Object value = lookup(path, scope);
        if (value != null) {
            return value;
        }
        if (fallback == null) {
            return null;
        }
        String trimmed = fallback;
        if ("true".equalsIgnoreCase(trimmed)) {
            return true;
        }
        if ("false".equalsIgnoreCase(trimmed)) {
            return false;
        }
        try {
            return OBJECT_MAPPER.readTree(trimmed).isNumber()
                    ? OBJECT_MAPPER.readTree(trimmed).numberValue() : trimmed;
        } catch (JacksonException ignored) {
            return trimmed;
        }
    }

    private static Object lookup(String path, Map<String, Object> scope) {
        Object current = scope;
        for (String part : path.split("\\.")) {
            if (current instanceof Map<?, ?> map) {
                current = map.get(part);
            } else if (current instanceof List<?> list) {
                try {
                    int index = Integer.parseInt(part);
                    current = index >= 0 && index < list.size() ? list.get(index) : null;
                } catch (NumberFormatException exception) {
                    return null;
                }
            } else {
                return null;
            }
            if (current == null) {
                return null;
            }
        }
        return current;
    }
}