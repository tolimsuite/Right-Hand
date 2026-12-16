package com.righthand.provider.tokenhub;

import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.StreamingTextProviderClient;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderOptions;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import com.righthand.provider.core.text.TextProviderTool;
import com.righthand.provider.core.text.TextProviderToolCall;
import com.righthand.provider.core.text.TextProviderToolCallDelta;
import com.righthand.provider.core.text.TextProviderUsage;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class TokenHubTextProviderClient implements TextProviderClient, StreamingTextProviderClient {
    public static final String PROTOCOL = "tokenhub-chat";
    static final String WAIT_TIMEOUT_HEADER = "X-Tokenhub-Wait-Timeout";
    private static final String DATA_PREFIX = "data:";
    private static final String STREAM_DONE = "[DONE]";
    private static final String INVALID_RESPONSE_MESSAGE = "TokenHub returned an invalid response.";
    private static final String EMPTY_RESULT_MESSAGE = "Text provider returned no content.";
    private static final String STREAM_INTERRUPTED_MESSAGE = "Text provider stream ended before completion.";
    private static final String STREAM_CANCELLED_MESSAGE = "Text provider stream was cancelled.";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;
    private final String waitTimeout;

    public TokenHubTextProviderClient(@Value("${right-hand.provider.tokenhub.wait-timeout:}") String waitTimeout) {
        this.restClient = RestClient.create();
        this.objectMapper = new ObjectMapper();
        this.waitTimeout = StringUtils.hasText(waitTimeout) ? waitTimeout.trim() : null;
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public TextProviderResult complete(TextProviderRequest request) {
        String endpoint = chatCompletionsEndpoint(request.baseUrl());
        Map<String, Object> body = chatRequest(request, false);
        try {
            return restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.APPLICATION_JSON)
                    .headers(headers -> applyHeaders(headers, request))
                    .body(body)
                    .exchange((httpRequest, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            throw httpError(response.getStatusCode().value(), response);
                        }
                        return parseResponse(readBody(response.getBody()));
                    });
        } catch (TextProviderException exception) {
            throw redactApiKey(exception, request.apiKey());
        } catch (RestClientException exception) {
            throw transportFailure(exception);
        }
    }

    @Override
    public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
        return stream(request, deltaListener, StreamCancellationToken.NONE);
    }

    @Override
    public TextProviderResult stream(
            TextProviderRequest request, DeltaListener deltaListener, StreamCancellationToken cancellationToken) {
        checkCancelled(cancellationToken);
        String endpoint = chatCompletionsEndpoint(request.baseUrl());
        Map<String, Object> body = chatRequest(request, true);
        try {
            return restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .headers(headers -> applyHeaders(headers, request))
                    .body(body)
                    .exchange((httpRequest, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            throw httpError(response.getStatusCode().value(), response);
                        }
                        checkCancelled(cancellationToken);
                        return readEventStream(response.getBody(), deltaListener, cancellationToken);
                    });
        } catch (TextProviderException exception) {
            throw redactApiKey(exception, request.apiKey());
        } catch (RestClientException exception) {
            checkCancelled(cancellationToken);
            throw transportFailure(exception);
        }
    }

    private Map<String, Object> chatRequest(TextProviderRequest request, boolean stream) {
        TextProviderOptions options = request.options();
        Map<String, Object> body = new LinkedHashMap<>();
        TokenHubTextProtocolSupport.applyExtraParameters(body, options.extraParameters());
        body.put("model", request.modelCode());
        body.put("messages", chatMessages(request.messages()));
        body.put("stream", stream);
        if (!options.tools().isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (TextProviderTool tool : options.tools()) {
                Map<String, Object> function = new LinkedHashMap<>();
                function.put("name", tool.name());
                if (StringUtils.hasText(tool.description())) {
                    function.put("description", tool.description());
                }
                function.put("parameters", tool.parameters());
                Map<String, Object> definition = new LinkedHashMap<>();
                definition.put("type", "function");
                definition.put("function", function);
                tools.add(definition);
            }
            body.put("tools", tools);
        }
        Object toolChoice = TokenHubTextProtocolSupport.toolChoiceValue(objectMapper, options.toolChoice());
        if (toolChoice != null) {
            body.put("tool_choice", toolChoice);
        }
        if (options.parallelToolCalls() != null) {
            body.put("parallel_tool_calls", options.parallelToolCalls());
        }
        if (options.temperature() != null) {
            body.put("temperature", options.temperature());
        }
        if (options.topP() != null) {
            body.put("top_p", options.topP());
        }
        if (options.maxTokens() != null) {
            body.put("max_tokens", options.maxTokens());
        }
        if (options.presencePenalty() != null) {
            body.put("presence_penalty", options.presencePenalty());
        }
        if (options.frequencyPenalty() != null) {
            body.put("frequency_penalty", options.frequencyPenalty());
        }
        if (options.seed() != null) {
            body.put("seed", options.seed());
        }
        if (StringUtils.hasText(options.reasoningEffort())) {
            body.put("reasoning_effort", options.reasoningEffort());
        }
        return body;
    }

    private static List<Map<String, Object>> chatMessages(List<TextProviderMessage> messages) {
        List<Map<String, Object>> mapped = new ArrayList<>();
        for (TextProviderMessage message : messages) {
            Map<String, Object> outgoing = new LinkedHashMap<>();
            outgoing.put("role", message.role());
            outgoing.put("content", message.content());
            if (!message.toolCalls().isEmpty()) {
                List<Map<String, Object>> toolCalls = new ArrayList<>();
                for (TextProviderToolCall call : message.toolCalls()) {
                    Map<String, Object> function = new LinkedHashMap<>();
                    function.put("name", call.name());
                    function.put("arguments", call.arguments() == null ? "" : call.arguments());
                    Map<String, Object> toolCall = new LinkedHashMap<>();
                    toolCall.put("id", call.id());
                    toolCall.put("type", "function");
                    toolCall.put("function", function);
                    toolCalls.add(toolCall);
                }
                outgoing.put("tool_calls", toolCalls);
            }
            if (StringUtils.hasText(message.toolCallId())) {
                outgoing.put("tool_call_id", message.toolCallId());
            }
            if (StringUtils.hasText(message.name())) {
                outgoing.put("name", message.name());
            }
            mapped.add(outgoing);
        }
        return mapped;
    }

    static String chatCompletionsEndpoint(String baseUrl) {
        if (!StringUtils.hasText(baseUrl)) {
            throw new TextProviderException(TokenHubErrorMapper.INVALID_REQUEST, "TokenHub base URL is required.");
        }
        String normalized = baseUrl.trim().replaceAll("/+$", "");
        if (!normalized.endsWith("/v1")) {
            normalized = normalized + "/v1";
        }
        return normalized + "/chat/completions";
    }

    private void applyHeaders(HttpHeaders headers, TextProviderRequest request) {
        if (StringUtils.hasText(request.apiKey())) {
            headers.setBearerAuth(request.apiKey());
        }
        if (waitTimeout != null) {
            headers.set(WAIT_TIMEOUT_HEADER, waitTimeout);
        }
    }

    private TextProviderException httpError(int status, ClientHttpResponse response) throws IOException {
        return TokenHubErrorMapper.fromHttpResponse(
                status,
                readBody(response.getBody()),
                response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
    }

    private TextProviderResult parseResponse(String responseBody) {
        JsonNode root = readJson(responseBody);
        if (root == null || !root.isObject()) {
            throw invalidResponse(null);
        }
        JsonNode error = root.get("error");
        if (error != null && !error.isNull()) {
            throw TokenHubErrorMapper.fromStreamError(error);
        }
        JsonNode choices = root.get("choices");
        if (choices == null || choices.isNull() || (choices.isArray() && choices.isEmpty())) {
            throw emptyResult();
        }
        if (!choices.isArray()) {
            throw invalidResponse(null);
        }
        JsonNode choice = choices.get(0);
        if (choice == null || !choice.isObject()) {
            throw invalidResponse(null);
        }
        JsonNode message = choice.get("message");
        if (message == null || message.isNull()) {
            throw emptyResult();
        }
        if (!message.isObject()) {
            throw invalidResponse(null);
        }
        String content = extractText(message.get("content"));
        List<TextProviderToolCall> toolCalls = parseToolCalls(message.get("tool_calls"));
        String reasoning = extractText(message.get("reasoning_content"));
        if (!StringUtils.hasText(content) && toolCalls.isEmpty()) {
            throw emptyResult();
        }
        return new TextProviderResult(
                content,
                StringUtils.hasText(reasoning) ? reasoning : null,
                toolCalls,
                parseUsage(root.get("usage")));
    }

    private static List<TextProviderToolCall> parseToolCalls(JsonNode toolCalls) {
        if (toolCalls == null || toolCalls.isNull()) {
            return List.of();
        }
        if (!toolCalls.isArray()) {
            throw invalidResponse(null);
        }
        List<TextProviderToolCall> parsed = new ArrayList<>();
        for (JsonNode toolCall : toolCalls) {
            if (toolCall == null || !toolCall.isObject()) {
                throw invalidResponse(null);
            }
            JsonNode function = toolCall.get("function");
            if (function != null && !function.isNull() && !function.isObject()) {
                throw invalidResponse(null);
            }
            String type = TokenHubTextProtocolSupport.text(toolCall, "type");
            String name = function == null || function.isNull()
                    ? null
                    : TokenHubTextProtocolSupport.text(function, "name");
            String arguments = function == null || function.isNull()
                    ? null
                    : TokenHubTextProtocolSupport.text(function, "arguments");
            parsed.add(new TextProviderToolCall(
                    TokenHubTextProtocolSupport.text(toolCall, "id"),
                    StringUtils.hasText(type) ? type : "function",
                    name,
                    arguments == null ? "" : arguments));
        }
        return parsed;
    }

    private static TextProviderUsage parseUsage(JsonNode usage) {
        if (usage == null || usage.isNull()) {
            return null;
        }
        if (!usage.isObject()) {
            throw invalidResponse(null);
        }
        long prompt = TokenHubTextProtocolSupport.longValue(usage, "prompt_tokens");
        long completion = TokenHubTextProtocolSupport.longValue(usage, "completion_tokens");
        JsonNode totalNode = usage.get("total_tokens");
        long total = totalNode == null || totalNode.isNull()
                ? prompt + completion
                : TokenHubTextProtocolSupport.longValue(usage, "total_tokens");
        JsonNode promptDetails = usage.get("prompt_tokens_details");
        long cached = promptDetails != null && promptDetails.isObject()
                ? TokenHubTextProtocolSupport.longValue(promptDetails, "cached_tokens")
                : 0L;
        JsonNode completionDetails = usage.get("completion_tokens_details");
        long reasoning = completionDetails != null && completionDetails.isObject()
                ? TokenHubTextProtocolSupport.longValue(completionDetails, "reasoning_tokens")
                : 0L;
        return new TextProviderUsage(prompt, completion, total, cached, reasoning);
    }

    private TextProviderResult readEventStream(
            InputStream body,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) throws IOException {
        checkCancelled(cancellationToken);
        cancellationToken.onCancel(body::close);
        ChatStreamState state = new ChatStreamState();
        try (BufferedReader reader = new BufferedReader(new InputStreamReader(body, StandardCharsets.UTF_8))) {
            StringBuilder eventData = new StringBuilder();
            boolean hasEventData = false;
            while (true) {
                checkCancelled(cancellationToken);
                String line = reader.readLine();
                if (line == null) {
                    break;
                }
                if (line.isEmpty()) {
                    if (hasEventData) {
                        if (consumeEvent(eventData.toString(), state, deltaListener, cancellationToken)) {
                            return completedStream(state);
                        }
                        eventData.setLength(0);
                        hasEventData = false;
                    }
                    continue;
                }
                if (!line.startsWith(DATA_PREFIX)) {
                    continue;
                }
                String value = line.substring(DATA_PREFIX.length());
                if (value.startsWith(" ")) {
                    value = value.substring(1);
                }
                if (hasEventData) {
                    eventData.append('\n');
                }
                eventData.append(value);
                hasEventData = true;
            }
            if (hasEventData && consumeEvent(eventData.toString(), state, deltaListener, cancellationToken)) {
                return completedStream(state);
            }
        } catch (IOException exception) {
            if (cancellationToken.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw cancelledStream(exception);
            }
            throw exception;
        }
        checkCancelled(cancellationToken);
        throw new TextProviderException("PROVIDER_STREAM_INTERRUPTED", STREAM_INTERRUPTED_MESSAGE);
    }

    private boolean consumeEvent(
            String payload,
            ChatStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        checkCancelled(cancellationToken);
        if (STREAM_DONE.equals(payload.trim())) {
            return true;
        }
        JsonNode chunk = readJson(payload);
        if (chunk == null || !chunk.isObject()) {
            throw invalidResponse(null);
        }
        JsonNode error = chunk.get("error");
        if (error != null && !error.isNull()) {
            throw TokenHubErrorMapper.fromStreamError(error);
        }
        JsonNode usage = chunk.get("usage");
        if (usage != null && !usage.isNull()) {
            TextProviderUsage parsedUsage = parseUsage(usage);
            state.usage = parsedUsage;
            checkCancelled(cancellationToken);
            deltaListener.onUsage(parsedUsage);
            checkCancelled(cancellationToken);
        }
        JsonNode choices = chunk.get("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            return false;
        }
        JsonNode choice = choices.get(0);
        if (choice == null || !choice.isObject()) {
            return false;
        }
        JsonNode delta = choice.get("delta");
        if (delta == null || !delta.isObject()) {
            return false;
        }
        String reasoning = extractText(delta.get("reasoning_content"));
        if (!reasoning.isEmpty()) {
            state.reasoning.append(reasoning);
            checkCancelled(cancellationToken);
            deltaListener.onReasoningDelta(reasoning);
            checkCancelled(cancellationToken);
        }
        String content = extractText(delta.get("content"));
        if (!content.isEmpty()) {
            state.content.append(content);
            checkCancelled(cancellationToken);
            deltaListener.onDelta(content);
            checkCancelled(cancellationToken);
        }
        consumeToolCallDeltas(delta, state, deltaListener, cancellationToken);
        return false;
    }

    private void consumeToolCallDeltas(
            JsonNode delta,
            ChatStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        JsonNode toolCalls = delta.get("tool_calls");
        if (toolCalls == null || toolCalls.isNull()) {
            return;
        }
        if (!toolCalls.isArray()) {
            throw invalidResponse(null);
        }
        for (int position = 0; position < toolCalls.size(); position++) {
            JsonNode toolCall = toolCalls.get(position);
            if (toolCall == null || !toolCall.isObject()) {
                throw invalidResponse(null);
            }
            int index = TokenHubTextProtocolSupport.intValue(toolCall, "index", position);
            JsonNode function = toolCall.get("function");
            if (function != null && !function.isNull() && !function.isObject()) {
                throw invalidResponse(null);
            }
            String id = TokenHubTextProtocolSupport.text(toolCall, "id");
            String type = TokenHubTextProtocolSupport.text(toolCall, "type");
            String name = function == null || function.isNull()
                    ? null
                    : TokenHubTextProtocolSupport.text(function, "name");
            String arguments = function == null || function.isNull()
                    ? null
                    : TokenHubTextProtocolSupport.text(function, "arguments");
            ChatToolCallState tool = state.toolCalls.computeIfAbsent(index, ChatToolCallState::new);
            if (StringUtils.hasText(id)) {
                tool.id = id;
            }
            if (StringUtils.hasText(type)) {
                tool.type = type;
            }
            if (name != null) {
                mergeToolName(tool.name, name);
            }
            if (arguments != null) {
                tool.arguments.append(arguments);
            }
            checkCancelled(cancellationToken);
            deltaListener.onToolCallDelta(new TextProviderToolCallDelta(index, id, type, name, arguments));
            checkCancelled(cancellationToken);
        }
    }

    private static void mergeToolName(StringBuilder accumulated, String name) {
        if (accumulated.length() == 0) {
            accumulated.append(name);
        } else if (!name.contentEquals(accumulated)) {
            if (name.startsWith(accumulated.toString())) {
                accumulated.setLength(0);
                accumulated.append(name);
            } else {
                accumulated.append(name);
            }
        }
    }

    private static String extractText(JsonNode content) {
        if (content == null || content.isNull()) {
            return "";
        }
        if (content.isString()) {
            return content.stringValue();
        }
        if (!content.isArray()) {
            throw invalidResponse(null);
        }
        StringBuilder text = new StringBuilder();
        for (JsonNode part : content) {
            if (!part.isObject()) {
                throw invalidResponse(null);
            }
            JsonNode type = part.get("type");
            if (type != null && !type.isNull() && (!type.isString() || !"text".equals(type.stringValue()))) {
                continue;
            }
            JsonNode value = part.get("text");
            if (value == null || value.isNull()) {
                continue;
            }
            if (!value.isString()) {
                throw invalidResponse(null);
            }
            text.append(value.stringValue());
        }
        return text.toString();
    }

    private JsonNode readJson(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw invalidResponse(exception);
        }
    }

    private static TextProviderResult completedStream(ChatStreamState state) {
        List<TextProviderToolCall> toolCalls = new ArrayList<>();
        for (ChatToolCallState tool : state.toolCalls.values()) {
            toolCalls.add(new TextProviderToolCall(
                    tool.id,
                    StringUtils.hasText(tool.type) ? tool.type : "function",
                    tool.name.toString(),
                    tool.arguments.toString()));
        }
        String content = state.content.toString();
        if (!StringUtils.hasText(content) && toolCalls.isEmpty()) {
            throw emptyResult();
        }
        return new TextProviderResult(
                content,
                state.reasoning.isEmpty() ? null : state.reasoning.toString(),
                toolCalls,
                state.usage);
    }

    private static TextProviderException emptyResult() {
        return new TextProviderException("PROVIDER_EMPTY_RESULT", EMPTY_RESULT_MESSAGE);
    }

    private static TextProviderException invalidResponse(Throwable cause) {
        if (cause == null) {
            return new TextProviderException("PROVIDER_INVALID_RESPONSE", INVALID_RESPONSE_MESSAGE);
        }
        return new TextProviderException("PROVIDER_INVALID_RESPONSE", INVALID_RESPONSE_MESSAGE, cause);
    }

    private static TextProviderException transportFailure(RestClientException exception) {
        if (exception instanceof ResourceAccessException) {
            return new TextProviderException(
                    TokenHubErrorMapper.UPSTREAM_UNAVAILABLE,
                    "TokenHub request failed (network error: " + exception.getClass().getSimpleName() + ").",
                    exception,
                    true);
        }
        return new TextProviderException(
                TokenHubErrorMapper.REQUEST_FAILED,
                "TokenHub request failed (" + exception.getClass().getSimpleName() + ").",
                exception,
                false);
    }

    private static TextProviderException redactApiKey(TextProviderException exception, String apiKey) {
        if (!StringUtils.hasText(apiKey)) {
            return exception;
        }
        String message = exception.getMessage();
        if (message == null || !message.contains(apiKey)) {
            return exception;
        }
        return new TextProviderException(
                exception.code(),
                message.replace(apiKey, "[REDACTED]"),
                exception.getCause(),
                exception.retryable(),
                exception.retryAfter());
    }

    private static void checkCancelled(StreamCancellationToken cancellationToken) {
        if (cancellationToken.isCancelled() || Thread.currentThread().isInterrupted()) {
            throw cancelledStream(null);
        }
    }

    private static TextProviderException cancelledStream(Throwable cause) {
        if (cause == null) {
            return new TextProviderException("PROVIDER_STREAM_CANCELLED", STREAM_CANCELLED_MESSAGE);
        }
        return new TextProviderException("PROVIDER_STREAM_CANCELLED", STREAM_CANCELLED_MESSAGE, cause);
    }

    private static String readBody(InputStream body) throws IOException {
        if (body == null) {
            return "";
        }
        return new String(body.readAllBytes(), StandardCharsets.UTF_8);
    }

    private static final class ChatStreamState {
        private final StringBuilder content = new StringBuilder();
        private final StringBuilder reasoning = new StringBuilder();
        private final Map<Integer, ChatToolCallState> toolCalls = new TreeMap<>();
        private TextProviderUsage usage;
    }

    private static final class ChatToolCallState {
        private final int index;
        private String id;
        private String type = "function";
        private final StringBuilder name = new StringBuilder();
        private final StringBuilder arguments = new StringBuilder();

        private ChatToolCallState(int index) {
            this.index = index;
        }
    }

}
