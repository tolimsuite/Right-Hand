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
import java.io.IOException;
import java.io.InputStream;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class TokenHubAnthropicTextProviderClient
        implements TextProviderClient, StreamingTextProviderClient {
    public static final String PROTOCOL = "tokenhub-anthropic-messages";
    static final String ANTHROPIC_VERSION = "2023-06-01";
    static final int DEFAULT_MAX_TOKENS = 4096;
    private static final String STREAM_DONE = "[DONE]";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public TokenHubAnthropicTextProviderClient() {
        this.restClient = RestClient.create();
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public TextProviderResult complete(TextProviderRequest request) {
        String endpoint = messagesEndpoint(request.baseUrl());
        Map<String, Object> body = requestBody(request, false);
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
                        return parseResponse(TokenHubTextProtocolSupport.readBody(response.getBody()));
                    });
        } catch (TextProviderException exception) {
            throw TokenHubTextProtocolSupport.redactApiKey(exception, request.apiKey());
        } catch (RestClientException exception) {
            throw TokenHubTextProtocolSupport.transportFailure(exception);
        }
    }

    @Override
    public TextProviderResult stream(TextProviderRequest request, DeltaListener deltaListener) {
        return stream(request, deltaListener, StreamCancellationToken.NONE);
    }

    @Override
    public TextProviderResult stream(
            TextProviderRequest request, DeltaListener deltaListener, StreamCancellationToken cancellationToken) {
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        String endpoint = messagesEndpoint(request.baseUrl());
        Map<String, Object> body = requestBody(request, true);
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
                        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                        return readEventStream(response.getBody(), deltaListener, cancellationToken);
                    });
        } catch (TextProviderException exception) {
            throw TokenHubTextProtocolSupport.redactApiKey(exception, request.apiKey());
        } catch (RestClientException exception) {
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            throw TokenHubTextProtocolSupport.transportFailure(exception);
        }
    }

    static String messagesEndpoint(String baseUrl) {
        return TokenHubTextProtocolSupport.endpoint(baseUrl, "/messages");
    }

    private static void applyHeaders(HttpHeaders headers, TextProviderRequest request) {
        if (StringUtils.hasText(request.apiKey())) {
            headers.set("x-api-key", request.apiKey());
        }
        headers.set("anthropic-version", ANTHROPIC_VERSION);
    }

    private Map<String, Object> requestBody(TextProviderRequest request, boolean stream) {
        TextProviderOptions options = request.options();
        List<String> systemMessages = new ArrayList<>();
        List<AnthropicMessage> messages = new ArrayList<>();
        boolean previousWasToolResult = false;
        for (TextProviderMessage message : request.messages()) {
            if ("system".equals(message.role())) {
                systemMessages.add(message.content() == null ? "" : message.content());
                continue;
            }
            if ("tool".equals(message.role())) {
                Map<String, Object> block = new LinkedHashMap<>();
                block.put("type", "tool_result");
                block.put("tool_use_id", message.toolCallId());
                block.put("content", message.content() == null ? "" : message.content());
                if (previousWasToolResult) {
                    @SuppressWarnings("unchecked")
                    List<Object> blocks = (List<Object>) messages.get(messages.size() - 1).content();
                    blocks.add(block);
                } else {
                    List<Object> blocks = new ArrayList<>();
                    blocks.add(block);
                    messages.add(new AnthropicMessage("user", blocks));
                }
                previousWasToolResult = true;
                continue;
            }
            previousWasToolResult = false;
            if (!message.toolCalls().isEmpty()) {
                List<Object> blocks = new ArrayList<>();
                if (StringUtils.hasText(message.content())) {
                    Map<String, Object> textBlock = new LinkedHashMap<>();
                    textBlock.put("type", "text");
                    textBlock.put("text", message.content());
                    blocks.add(textBlock);
                }
                for (TextProviderToolCall call : message.toolCalls()) {
                    Map<String, Object> toolUse = new LinkedHashMap<>();
                    toolUse.put("type", "tool_use");
                    toolUse.put("id", call.id());
                    toolUse.put("name", call.name());
                    toolUse.put("input", toolInput(call.arguments()));
                    blocks.add(toolUse);
                }
                messages.add(new AnthropicMessage(message.role(), blocks));
                continue;
            }
            messages.add(new AnthropicMessage(message.role(), message.content()));
        }
        Map<String, Object> body = new LinkedHashMap<>();
        TokenHubTextProtocolSupport.applyExtraParameters(body, options.extraParameters());
        body.put("model", request.modelCode());
        body.put("max_tokens", options.maxTokens() != null ? options.maxTokens() : DEFAULT_MAX_TOKENS);
        String system = String.join("\n", systemMessages);
        if (!system.isEmpty()) {
            body.put("system", system);
        }
        body.put("messages", messages);
        body.put("stream", stream);
        if (!options.tools().isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (TextProviderTool tool : options.tools()) {
                Map<String, Object> definition = new LinkedHashMap<>();
                definition.put("name", tool.name());
                if (StringUtils.hasText(tool.description())) {
                    definition.put("description", tool.description());
                }
                definition.put("input_schema", tool.parameters());
                tools.add(definition);
            }
            body.put("tools", tools);
        }
        Object toolChoice = anthropicToolChoice(options.toolChoice(), options.parallelToolCalls());
        if (toolChoice != null) {
            body.put("tool_choice", toolChoice);
        }
        if (options.temperature() != null) {
            body.put("temperature", options.temperature());
        }
        if (options.topP() != null) {
            body.put("top_p", options.topP());
        }
        return body;
    }

    private Object toolInput(String arguments) {
        if (!StringUtils.hasText(arguments)) {
            return Map.of();
        }
        try {
            JsonNode parsed = objectMapper.readTree(arguments);
            if (parsed == null || parsed.isNull()) {
                return Map.of();
            }
            return parsed;
        } catch (JacksonException exception) {
            return Map.of();
        }
    }

    private Object anthropicToolChoice(String toolChoice, Boolean parallelToolCalls) {
        Map<String, Object> choice = null;
        if (StringUtils.hasText(toolChoice)) {
            String trimmed = toolChoice.trim();
            if (trimmed.startsWith("{")) {
                try {
                    JsonNode parsed = objectMapper.readTree(trimmed);
                    if (parsed != null && parsed.isObject()) {
                        choice = new LinkedHashMap<>();
                        for (Map.Entry<String, JsonNode> property : parsed.properties()) {
                            choice.put(property.getKey(), objectMapper.convertValue(property.getValue(), Object.class));
                        }
                    }
                } catch (JacksonException exception) {
                    choice = null;
                }
            }
            if (choice == null) {
                choice = new LinkedHashMap<>();
                String normalized = trimmed.toLowerCase(Locale.ROOT);
                switch (normalized) {
                    case "auto", "none", "any" -> choice.put("type", normalized);
                    case "required" -> choice.put("type", "any");
                    default -> {
                        choice.put("type", "tool");
                        choice.put("name", trimmed);
                    }
                }
            }
        }
        if (Boolean.FALSE.equals(parallelToolCalls)) {
            if (choice == null) {
                choice = new LinkedHashMap<>();
                choice.put("type", "auto");
            }
            choice.put("disable_parallel_tool_use", true);
        }
        return choice;
    }

    private static TextProviderException httpError(int status, ClientHttpResponse response) throws IOException {
        return TokenHubErrorMapper.fromHttpResponse(
                status,
                TokenHubTextProtocolSupport.readBody(response.getBody()),
                response.getHeaders().getFirst(HttpHeaders.RETRY_AFTER));
    }

    private TextProviderResult parseResponse(String responseBody) {
        JsonNode root = TokenHubTextProtocolSupport.readJson(objectMapper, responseBody);
        if (root == null || !root.isObject()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        JsonNode error = root.get("error");
        if (error != null && !error.isNull()) {
            throw TokenHubErrorMapper.fromStreamError(error);
        }
        if ("error".equals(TokenHubTextProtocolSupport.text(root, "type"))) {
            throw TokenHubErrorMapper.fromStreamError(root);
        }
        JsonNode content = root.get("content");
        if (content == null || content.isNull()) {
            throw TokenHubTextProtocolSupport.emptyResult();
        }
        if (!content.isArray()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        StringBuilder text = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        List<TextProviderToolCall> toolCalls = new ArrayList<>();
        for (JsonNode block : content) {
            if (block == null || !block.isObject()) {
                throw TokenHubTextProtocolSupport.invalidResponse(null);
            }
            String blockType = TokenHubTextProtocolSupport.text(block, "type");
            if ("text".equals(blockType)) {
                String value = TokenHubTextProtocolSupport.text(block, "text");
                if (value != null) {
                    text.append(value);
                }
            } else if ("thinking".equals(blockType)) {
                String value = TokenHubTextProtocolSupport.text(block, "thinking");
                if (value != null) {
                    reasoning.append(value);
                }
            } else if ("tool_use".equals(blockType)) {
                toolCalls.add(toolUse(block));
            }
        }
        if (!StringUtils.hasText(text) && toolCalls.isEmpty()) {
            throw TokenHubTextProtocolSupport.emptyResult();
        }
        return new TextProviderResult(
                text.toString(),
                reasoning.isEmpty() ? null : reasoning.toString(),
                toolCalls,
                parseUsage(root.get("usage")));
    }

    private TextProviderToolCall toolUse(JsonNode block) {
        return new TextProviderToolCall(
                TokenHubTextProtocolSupport.text(block, "id"),
                "function",
                TokenHubTextProtocolSupport.text(block, "name"),
                serializeInput(block.get("input")));
    }

    private String serializeInput(JsonNode input) {
        if (input == null || input.isNull()) {
            return "{}";
        }
        try {
            return objectMapper.writeValueAsString(input);
        } catch (JacksonException exception) {
            throw TokenHubTextProtocolSupport.invalidResponse(exception);
        }
    }

    private static TextProviderUsage parseUsage(JsonNode usage) {
        if (usage == null || usage.isNull()) {
            return null;
        }
        if (!usage.isObject()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        long input = TokenHubTextProtocolSupport.longValue(usage, "input_tokens");
        long cacheRead = TokenHubTextProtocolSupport.longValue(usage, "cache_read_input_tokens");
        long cacheCreation = TokenHubTextProtocolSupport.longValue(usage, "cache_creation_input_tokens");
        long output = TokenHubTextProtocolSupport.longValue(usage, "output_tokens");
        long prompt = input + cacheRead + cacheCreation;
        return new TextProviderUsage(prompt, output, prompt + output, cacheRead, 0L);
    }

    private TextProviderResult readEventStream(
            InputStream body, DeltaListener deltaListener, StreamCancellationToken cancellationToken) throws IOException {
        AnthropicStreamState state = new AnthropicStreamState();
        boolean terminal = TokenHubTextProtocolSupport.readEventStream(
                body, cancellationToken, event -> consumeEvent(event, state, deltaListener, cancellationToken));
        if (!terminal) {
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            throw TokenHubTextProtocolSupport.interruptedStream();
        }
        if (state.hasUsage && !state.usageEmitted) {
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            deltaListener.onUsage(usageOf(state));
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        }
        List<TextProviderToolCall> toolCalls = buildToolCalls(state);
        String content = state.content.toString();
        if (!StringUtils.hasText(content) && toolCalls.isEmpty()) {
            throw TokenHubTextProtocolSupport.emptyResult();
        }
        return new TextProviderResult(
                content,
                state.reasoning.isEmpty() ? null : state.reasoning.toString(),
                toolCalls,
                state.hasUsage ? usageOf(state) : null);
    }

    private boolean consumeEvent(
            TokenHubTextProtocolSupport.SseEvent event,
            AnthropicStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        if (STREAM_DONE.equals(event.data().trim())) {
            return true;
        }
        JsonNode node = TokenHubTextProtocolSupport.readJson(objectMapper, event.data());
        if (node == null || !node.isObject()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        String type = TokenHubTextProtocolSupport.text(node, "type");
        if (!StringUtils.hasText(type)) {
            type = event.name();
        }
        if (type == null) {
            type = "";
        }
        switch (type) {
            case "message_start" -> handleMessageStart(node, state);
            case "content_block_start" ->
                handleContentBlockStart(node, state, deltaListener, cancellationToken);
            case "content_block_delta" ->
                handleContentBlockDelta(node, state, deltaListener, cancellationToken);
            case "message_delta" -> handleMessageDelta(node, state, deltaListener, cancellationToken);
            case "message_stop" -> {
                return true;
            }
            case "error" -> throw streamError(node);
            case "ping" -> {
            }
            default -> {
            }
        }
        return false;
    }

    private void handleMessageStart(JsonNode event, AnthropicStreamState state) {
        JsonNode message = event.get("message");
        if (message == null || !message.isObject()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        applyUsage(message.get("usage"), state);
    }

    private void handleContentBlockStart(
            JsonNode event,
            AnthropicStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        JsonNode block = event.get("content_block");
        if (block == null || !block.isObject()) {
            return;
        }
        int index = TokenHubTextProtocolSupport.intValue(event, "index", 0);
        String blockType = TokenHubTextProtocolSupport.text(block, "type");
        if ("text".equals(blockType)) {
            String text = TokenHubTextProtocolSupport.text(block, "text");
            if (text != null && !text.isEmpty()) {
                state.content.append(text);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                deltaListener.onDelta(text);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            }
        } else if ("thinking".equals(blockType)) {
            String thinking = TokenHubTextProtocolSupport.text(block, "thinking");
            if (thinking != null && !thinking.isEmpty()) {
                state.reasoning.append(thinking);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                deltaListener.onReasoningDelta(thinking);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            }
        } else if ("tool_use".equals(blockType)) {
            AnthropicToolCallState tool = state.toolCalls.computeIfAbsent(index, AnthropicToolCallState::new);
            tool.id = TokenHubTextProtocolSupport.text(block, "id");
            tool.name = TokenHubTextProtocolSupport.text(block, "name");
            tool.initialInput = block.get("input");
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            deltaListener.onToolCallDelta(new TextProviderToolCallDelta(
                    index, tool.id, "function", tool.name, ""));
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        }
    }

    private void handleContentBlockDelta(
            JsonNode event,
            AnthropicStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        JsonNode delta = event.get("delta");
        if (delta == null || !delta.isObject()) {
            return;
        }
        int index = TokenHubTextProtocolSupport.intValue(event, "index", 0);
        String deltaType = TokenHubTextProtocolSupport.text(delta, "type");
        if ("text_delta".equals(deltaType)) {
            String text = TokenHubTextProtocolSupport.text(delta, "text");
            if (text != null && !text.isEmpty()) {
                state.content.append(text);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                deltaListener.onDelta(text);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            }
        } else if ("thinking_delta".equals(deltaType)) {
            String thinking = TokenHubTextProtocolSupport.text(delta, "thinking");
            if (thinking != null && !thinking.isEmpty()) {
                state.reasoning.append(thinking);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                deltaListener.onReasoningDelta(thinking);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            }
        } else if ("input_json_delta".equals(deltaType)) {
            String partial = TokenHubTextProtocolSupport.text(delta, "partial_json");
            if (partial != null && !partial.isEmpty()) {
                AnthropicToolCallState tool = state.toolCalls.computeIfAbsent(index, AnthropicToolCallState::new);
                tool.arguments.append(partial);
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                deltaListener.onToolCallDelta(new TextProviderToolCallDelta(index, null, null, null, partial));
                TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            }
        }
    }

    private void handleMessageDelta(
            JsonNode event,
            AnthropicStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        JsonNode usage = event.get("usage");
        if (usage == null || usage.isNull()) {
            return;
        }
        applyUsage(usage, state);
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        deltaListener.onUsage(usageOf(state));
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        state.usageEmitted = true;
    }

    private static void applyUsage(JsonNode usage, AnthropicStreamState state) {
        if (usage == null || usage.isNull()) {
            return;
        }
        if (!usage.isObject()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        state.hasUsage = true;
        JsonNode input = usage.get("input_tokens");
        if (input != null && input.isNumber()) {
            state.inputTokens = input.longValue();
        }
        JsonNode cacheRead = usage.get("cache_read_input_tokens");
        if (cacheRead != null && cacheRead.isNumber()) {
            state.cacheReadInputTokens = cacheRead.longValue();
        }
        JsonNode cacheCreation = usage.get("cache_creation_input_tokens");
        if (cacheCreation != null && cacheCreation.isNumber()) {
            state.cacheCreationInputTokens = cacheCreation.longValue();
        }
        JsonNode output = usage.get("output_tokens");
        if (output != null && output.isNumber()) {
            state.outputTokens = output.longValue();
        }
    }

    private static TextProviderUsage usageOf(AnthropicStreamState state) {
        long prompt = state.inputTokens + state.cacheReadInputTokens + state.cacheCreationInputTokens;
        return new TextProviderUsage(
                prompt, state.outputTokens, prompt + state.outputTokens, state.cacheReadInputTokens, 0L);
    }

    private List<TextProviderToolCall> buildToolCalls(AnthropicStreamState state) {
        List<TextProviderToolCall> toolCalls = new ArrayList<>();
        for (AnthropicToolCallState tool : state.toolCalls.values()) {
            String arguments = tool.arguments.length() > 0
                    ? tool.arguments.toString()
                    : serializeInput(tool.initialInput);
            toolCalls.add(new TextProviderToolCall(tool.id, "function", tool.name, arguments));
        }
        return toolCalls;
    }

    private TextProviderException streamError(JsonNode event) {
        JsonNode error = event.get("error");
        if (error != null && !error.isNull()) {
            return TokenHubErrorMapper.fromStreamError(error);
        }
        return TokenHubErrorMapper.fromStreamError(event);
    }

    private record AnthropicMessage(String role, Object content) {
    }

    private static final class AnthropicStreamState {
        private final StringBuilder content = new StringBuilder();
        private final StringBuilder reasoning = new StringBuilder();
        private final Map<Integer, AnthropicToolCallState> toolCalls = new TreeMap<>();
        private long inputTokens;
        private long cacheReadInputTokens;
        private long cacheCreationInputTokens;
        private long outputTokens;
        private boolean hasUsage;
        private boolean usageEmitted;
    }

    private static final class AnthropicToolCallState {
        private final int index;
        private String id;
        private String name;
        private JsonNode initialInput;
        private final StringBuilder arguments = new StringBuilder();

        private AnthropicToolCallState(int index) {
            this.index = index;
        }
    }
}
