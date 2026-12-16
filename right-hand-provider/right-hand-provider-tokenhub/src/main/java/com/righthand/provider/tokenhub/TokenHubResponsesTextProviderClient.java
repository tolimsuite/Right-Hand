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
import java.util.Map;
import java.util.TreeMap;
import org.springframework.http.HttpHeaders;
import org.springframework.http.MediaType;
import org.springframework.http.client.ClientHttpResponse;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class TokenHubResponsesTextProviderClient
        implements TextProviderClient, StreamingTextProviderClient {
    public static final String PROTOCOL = "tokenhub-responses";
    private static final String STREAM_DONE = "[DONE]";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public TokenHubResponsesTextProviderClient() {
        this.restClient = RestClient.create();
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public TextProviderResult complete(TextProviderRequest request) {
        String endpoint = responsesEndpoint(request.baseUrl());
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
        String endpoint = responsesEndpoint(request.baseUrl());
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

    static String responsesEndpoint(String baseUrl) {
        return TokenHubTextProtocolSupport.endpoint(baseUrl, "/responses");
    }

    private static void applyHeaders(HttpHeaders headers, TextProviderRequest request) {
        if (StringUtils.hasText(request.apiKey())) {
            headers.setBearerAuth(request.apiKey());
        }
    }

    private Map<String, Object> requestBody(TextProviderRequest request, boolean stream) {
        TextProviderOptions options = request.options();
        List<String> systemMessages = new ArrayList<>();
        List<Object> input = new ArrayList<>();
        for (TextProviderMessage message : request.messages()) {
            if ("system".equals(message.role())) {
                systemMessages.add(message.content() == null ? "" : message.content());
                continue;
            }
            if ("tool".equals(message.role())) {
                Map<String, Object> toolOutput = new LinkedHashMap<>();
                toolOutput.put("type", "function_call_output");
                toolOutput.put("call_id", message.toolCallId());
                toolOutput.put("output", message.content() == null ? "" : message.content());
                input.add(toolOutput);
                continue;
            }
            if ("assistant".equals(message.role()) && !message.toolCalls().isEmpty()) {
                if (StringUtils.hasText(message.content())) {
                    input.add(new ResponsesInputMessage("message", message.role(), message.content()));
                }
                for (TextProviderToolCall call : message.toolCalls()) {
                    Map<String, Object> functionCall = new LinkedHashMap<>();
                    functionCall.put("type", "function_call");
                    functionCall.put("call_id", call.id());
                    functionCall.put("name", call.name());
                    functionCall.put("arguments", call.arguments() == null ? "" : call.arguments());
                    input.add(functionCall);
                }
                continue;
            }
            {
                input.add(new ResponsesInputMessage("message", message.role(), message.content()));
            }
        }
        Map<String, Object> body = new LinkedHashMap<>();
        TokenHubTextProtocolSupport.applyExtraParameters(body, options.extraParameters());
        body.put("model", request.modelCode());
        String instructions = String.join("\n", systemMessages);
        if (!instructions.isEmpty()) {
            body.put("instructions", instructions);
        }
        body.put("input", input);
        body.put("stream", stream);
        if (!options.tools().isEmpty()) {
            List<Map<String, Object>> tools = new ArrayList<>();
            for (TextProviderTool tool : options.tools()) {
                Map<String, Object> definition = new LinkedHashMap<>();
                definition.put("type", "function");
                definition.put("name", tool.name());
                if (StringUtils.hasText(tool.description())) {
                    definition.put("description", tool.description());
                }
                definition.put("parameters", tool.parameters());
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
            body.put("max_output_tokens", options.maxTokens());
        }
        if (StringUtils.hasText(options.reasoningEffort())) {
            Map<String, Object> reasoning = new LinkedHashMap<>();
            reasoning.put("effort", options.reasoningEffort());
            body.put("reasoning", reasoning);
        }
        return body;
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
        if ("failed".equals(TokenHubTextProtocolSupport.text(root, "status"))) {
            throw new TextProviderException(TokenHubErrorMapper.REQUEST_FAILED, "TokenHub response failed.");
        }
        ParsedOutput output = parseOutput(root.get("output"));
        List<TextProviderToolCall> toolCalls = output.toolCalls().stream()
                .map(IndexedToolCall::call)
                .toList();
        if (!StringUtils.hasText(output.content()) && toolCalls.isEmpty()) {
            throw TokenHubTextProtocolSupport.emptyResult();
        }
        return new TextProviderResult(
                output.content(),
                output.reasoningContent().isEmpty() ? null : output.reasoningContent(),
                toolCalls,
                parseUsage(root.get("usage")));
    }

    private TextProviderResult readEventStream(
            InputStream body, DeltaListener deltaListener, StreamCancellationToken cancellationToken) throws IOException {
        ResponsesStreamState state = new ResponsesStreamState();
        boolean terminal = TokenHubTextProtocolSupport.readEventStream(
                body, cancellationToken, event -> consumeEvent(event, state, deltaListener, cancellationToken));
        if (!terminal) {
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            throw TokenHubTextProtocolSupport.interruptedStream();
        }
        if (state.finalResponse != null) {
            applyFinalResponse(state, deltaListener, cancellationToken);
        }
        List<TextProviderToolCall> toolCalls = finalizeToolCalls(state, deltaListener, cancellationToken);
        String content = state.content.toString();
        if (!StringUtils.hasText(content) && toolCalls.isEmpty()) {
            throw TokenHubTextProtocolSupport.emptyResult();
        }
        return new TextProviderResult(
                content,
                state.reasoning.isEmpty() ? null : state.reasoning.toString(),
                toolCalls,
                state.usage);
    }

    private boolean consumeEvent(
            TokenHubTextProtocolSupport.SseEvent event,
            ResponsesStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        String payload = event.data();
        if (STREAM_DONE.equals(payload.trim())) {
            return true;
        }
        JsonNode node = TokenHubTextProtocolSupport.readJson(objectMapper, payload);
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
            case "error" -> throw streamError(node);
            case "response.failed" -> throw failedStreamError(node);
            case "response.output_text.delta" ->
                emitDelta(node, "delta", state.content, deltaListener::onDelta, cancellationToken);
            case "response.reasoning_summary_text.delta" ->
                emitDelta(node, "delta", state.reasoning, deltaListener::onReasoningDelta, cancellationToken);
            case "response.output_item.added" ->
                handleOutputItemAdded(node, state, deltaListener, cancellationToken);
            case "response.function_call_arguments.delta" ->
                handleArgumentsDelta(node, state, deltaListener, cancellationToken);
            case "response.function_call_arguments.done" -> handleArgumentsDone(node, state);
            case "response.output_item.done" -> handleOutputItemDone(node, state);
            case "response.completed", "response.incomplete" -> {
                JsonNode response = node.get("response");
                if (response == null || !response.isObject()) {
                    throw TokenHubTextProtocolSupport.invalidResponse(null);
                }
                state.finalResponse = response;
                return true;
            }
            default -> {
            }
        }
        return false;
    }

    private void emitDelta(
            JsonNode event,
            String field,
            StringBuilder accumulator,
            java.util.function.Consumer<String> listener,
            StreamCancellationToken cancellationToken) {
        String delta = TokenHubTextProtocolSupport.text(event, field);
        if (delta == null || delta.isEmpty()) {
            return;
        }
        accumulator.append(delta);
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        listener.accept(delta);
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
    }

    private void handleOutputItemAdded(
            JsonNode event,
            ResponsesStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        JsonNode item = event.get("item");
        if (item == null || !item.isObject()
                || !"function_call".equals(TokenHubTextProtocolSupport.text(item, "type"))) {
            return;
        }
        int index = toolIndex(event, state);
        ResponsesToolCallState tool = state.toolCalls.computeIfAbsent(index, ResponsesToolCallState::new);
        mergeToolMetadata(tool, item);
        String arguments = TokenHubTextProtocolSupport.text(item, "arguments");
        if (arguments != null && !arguments.isEmpty() && tool.arguments.isEmpty()) {
            tool.arguments.append(arguments);
        }
        if (!tool.startEmitted) {
            String initial = arguments == null ? "" : arguments;
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            deltaListener.onToolCallDelta(new TextProviderToolCallDelta(
                    index, tool.id, "function", tool.name, initial));
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            tool.startEmitted = true;
            tool.emittedArguments.append(initial);
        }
    }

    private void handleArgumentsDelta(
            JsonNode event,
            ResponsesStreamState state,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        int index = toolIndex(event, state);
        ResponsesToolCallState tool = state.toolCalls.computeIfAbsent(index, ResponsesToolCallState::new);
        String itemId = TokenHubTextProtocolSupport.text(event, "item_id");
        if (!StringUtils.hasText(tool.id) && StringUtils.hasText(itemId)) {
            tool.id = itemId;
        }
        String delta = TokenHubTextProtocolSupport.text(event, "delta");
        if (delta == null || delta.isEmpty()) {
            return;
        }
        tool.arguments.append(delta);
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        deltaListener.onToolCallDelta(new TextProviderToolCallDelta(index, null, null, null, delta));
        TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        tool.emittedArguments.append(delta);
    }

    private void handleArgumentsDone(JsonNode event, ResponsesStreamState state) {
        int index = toolIndex(event, state);
        ResponsesToolCallState tool = state.toolCalls.computeIfAbsent(index, ResponsesToolCallState::new);
        String arguments = TokenHubTextProtocolSupport.text(event, "arguments");
        if (arguments != null) {
            tool.completedArguments = arguments;
        }
    }

    private void handleOutputItemDone(JsonNode event, ResponsesStreamState state) {
        JsonNode item = event.get("item");
        if (item == null || !item.isObject()) {
            return;
        }
        String itemType = TokenHubTextProtocolSupport.text(item, "type");
        if ("message".equals(itemType)) {
            if (state.content.isEmpty()) {
                appendMessageContent(item.get("content"), state.content);
            }
        } else if ("reasoning".equals(itemType)) {
            if (state.reasoning.isEmpty()) {
                appendReasoningSummary(item.get("summary"), state.reasoning);
            }
        } else if ("function_call".equals(itemType)) {
            int index = toolIndex(event, state);
            ResponsesToolCallState tool = state.toolCalls.computeIfAbsent(index, ResponsesToolCallState::new);
            mergeToolMetadata(tool, item);
            String arguments = TokenHubTextProtocolSupport.text(item, "arguments");
            if (arguments != null) {
                tool.completedArguments = arguments;
            }
        }
    }

    private int toolIndex(JsonNode event, ResponsesStreamState state) {
        int index = TokenHubTextProtocolSupport.intValue(event, "output_index", -1);
        if (index >= 0) {
            return index;
        }
        String itemId = TokenHubTextProtocolSupport.text(event, "item_id");
        if (StringUtils.hasText(itemId)) {
            for (ResponsesToolCallState tool : state.toolCalls.values()) {
                if (itemId.equals(tool.id)) {
                    return tool.index;
                }
            }
        }
        return 0;
    }

    private static void mergeToolMetadata(ResponsesToolCallState tool, JsonNode item) {
        String id = TokenHubTextProtocolSupport.text(item, "call_id");
        if (!StringUtils.hasText(id)) {
            id = TokenHubTextProtocolSupport.text(item, "id");
        }
        if (StringUtils.hasText(id)) {
            tool.id = id;
        }
        String name = TokenHubTextProtocolSupport.text(item, "name");
        if (name != null) {
            tool.name = name;
        }
    }

    private TextProviderException streamError(JsonNode event) {
        JsonNode error = event.get("error");
        if (error != null && !error.isNull()) {
            return TokenHubErrorMapper.fromStreamError(error);
        }
        return TokenHubErrorMapper.fromStreamError(event);
    }

    private TextProviderException failedStreamError(JsonNode event) {
        JsonNode response = event.get("response");
        JsonNode error = response != null && response.isObject() ? response.get("error") : null;
        if (error == null || error.isNull()) {
            error = event.get("error");
        }
        if (error != null && !error.isNull()) {
            return TokenHubErrorMapper.fromStreamError(error);
        }
        return new TextProviderException(TokenHubErrorMapper.REQUEST_FAILED, "TokenHub response failed.");
    }

    private void applyFinalResponse(
            ResponsesStreamState state, DeltaListener deltaListener, StreamCancellationToken cancellationToken) {
        JsonNode response = state.finalResponse;
        JsonNode error = response.get("error");
        if (error != null && !error.isNull()) {
            throw TokenHubErrorMapper.fromStreamError(error);
        }
        if ("failed".equals(TokenHubTextProtocolSupport.text(response, "status"))) {
            throw new TextProviderException(TokenHubErrorMapper.REQUEST_FAILED, "TokenHub response failed.");
        }
        TextProviderUsage usage = parseUsage(response.get("usage"));
        if (usage != null) {
            state.usage = usage;
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            deltaListener.onUsage(usage);
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
        }
        ParsedOutput output = parseOutput(response.get("output"));
        state.finalOutput = output;
        if (state.content.isEmpty() && !output.content().isEmpty()) {
            state.content.append(output.content());
        }
        if (state.reasoning.isEmpty() && !output.reasoningContent().isEmpty()) {
            state.reasoning.append(output.reasoningContent());
        }
    }

    private List<TextProviderToolCall> finalizeToolCalls(
            ResponsesStreamState state, DeltaListener deltaListener, StreamCancellationToken cancellationToken) {
        Map<Integer, ResponsesToolCallState> remaining = new LinkedHashMap<>(state.toolCalls);
        List<TextProviderToolCall> result = new ArrayList<>();
        if (state.finalOutput != null) {
            for (IndexedToolCall indexed : state.finalOutput.toolCalls()) {
                ResponsesToolCallState tool = matchToolState(indexed, remaining);
                TextProviderToolCall call = tool == null ? indexed.call() : combineToolCall(tool, indexed.call());
                if (tool == null) {
                    TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                    deltaListener.onToolCallDelta(new TextProviderToolCallDelta(
                            indexed.index(), call.id(), call.type(), call.name(), call.arguments()));
                    TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
                } else {
                    remaining.remove(tool.index);
                    emitMissingArguments(tool, call, deltaListener, cancellationToken);
                }
                result.add(call);
            }
        }
        for (ResponsesToolCallState tool : remaining.values()) {
            TextProviderToolCall call = combineToolCall(tool, null);
            emitMissingArguments(tool, call, deltaListener, cancellationToken);
            result.add(call);
        }
        return result;
    }

    private static ResponsesToolCallState matchToolState(
            IndexedToolCall indexed, Map<Integer, ResponsesToolCallState> remaining) {
        ResponsesToolCallState byIndex = remaining.get(indexed.index());
        if (byIndex != null) {
            return byIndex;
        }
        String id = indexed.call().id();
        if (StringUtils.hasText(id)) {
            for (ResponsesToolCallState tool : remaining.values()) {
                if (id.equals(tool.id)) {
                    return tool;
                }
            }
        }
        return null;
    }

    private static TextProviderToolCall combineToolCall(
            ResponsesToolCallState tool, TextProviderToolCall parsed) {
        if (parsed == null) {
            return new TextProviderToolCall(
                    tool.id,
                    StringUtils.hasText(tool.type) ? tool.type : "function",
                    tool.name,
                    effectiveArguments(tool));
        }
        String id = StringUtils.hasText(parsed.id()) ? parsed.id() : tool.id;
        String name = StringUtils.hasText(parsed.name()) ? parsed.name() : tool.name;
        String arguments = parsed.arguments();
        if (arguments == null || (arguments.isEmpty() && !tool.arguments.isEmpty())) {
            arguments = effectiveArguments(tool);
        }
        return new TextProviderToolCall(id, "function", name, arguments == null ? "" : arguments);
    }

    private static String effectiveArguments(ResponsesToolCallState tool) {
        if (tool.completedArguments != null && !tool.completedArguments.isEmpty()) {
            return tool.completedArguments;
        }
        return tool.arguments.toString();
    }

    private void emitMissingArguments(
            ResponsesToolCallState tool,
            TextProviderToolCall call,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        String emitted = tool.emittedArguments.toString();
        String arguments = call.arguments() == null ? "" : call.arguments();
        if (!tool.startEmitted) {
            String remaining = arguments.startsWith(emitted) ? arguments.substring(emitted.length()) : "";
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            deltaListener.onToolCallDelta(new TextProviderToolCallDelta(
                    tool.index, call.id(), call.type(), call.name(), remaining));
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            tool.startEmitted = true;
            tool.emittedArguments.append(remaining);
            return;
        }
        if (arguments.startsWith(emitted) && arguments.length() > emitted.length()) {
            String suffix = arguments.substring(emitted.length());
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            deltaListener.onToolCallDelta(new TextProviderToolCallDelta(tool.index, null, null, null, suffix));
            TokenHubTextProtocolSupport.checkCancelled(cancellationToken);
            tool.emittedArguments.append(suffix);
        }
    }

    private static ParsedOutput parseOutput(JsonNode output) {
        if (output == null || output.isNull()) {
            return new ParsedOutput("", "", List.of());
        }
        if (!output.isArray()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        StringBuilder content = new StringBuilder();
        StringBuilder reasoning = new StringBuilder();
        List<IndexedToolCall> toolCalls = new ArrayList<>();
        for (int index = 0; index < output.size(); index++) {
            JsonNode item = output.get(index);
            if (item == null || !item.isObject()) {
                throw TokenHubTextProtocolSupport.invalidResponse(null);
            }
            String type = TokenHubTextProtocolSupport.text(item, "type");
            if ("message".equals(type)) {
                appendMessageContent(item.get("content"), content);
            } else if ("reasoning".equals(type)) {
                appendReasoningSummary(item.get("summary"), reasoning);
            } else if ("function_call".equals(type)) {
                toolCalls.add(new IndexedToolCall(index, functionCall(item)));
            }
        }
        return new ParsedOutput(content.toString(), reasoning.toString(), toolCalls);
    }

    private static void appendMessageContent(JsonNode content, StringBuilder output) {
        if (content == null || content.isNull()) {
            return;
        }
        if (content.isString()) {
            output.append(content.stringValue());
            return;
        }
        if (!content.isArray()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        for (JsonNode part : content) {
            if (part == null || !part.isObject()) {
                throw TokenHubTextProtocolSupport.invalidResponse(null);
            }
            String type = TokenHubTextProtocolSupport.text(part, "type");
            if (type != null && !"output_text".equals(type) && !"text".equals(type)) {
                continue;
            }
            String text = TokenHubTextProtocolSupport.text(part, "text");
            if (text != null) {
                output.append(text);
            }
        }
    }

    private static void appendReasoningSummary(JsonNode summary, StringBuilder output) {
        if (summary == null || summary.isNull()) {
            return;
        }
        if (summary.isString()) {
            output.append(summary.stringValue());
            return;
        }
        if (!summary.isArray()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        for (JsonNode part : summary) {
            if (part == null || !part.isObject()) {
                throw TokenHubTextProtocolSupport.invalidResponse(null);
            }
            String text = TokenHubTextProtocolSupport.text(part, "text");
            if (text != null) {
                output.append(text);
            }
        }
    }

    private static TextProviderToolCall functionCall(JsonNode item) {
        String id = TokenHubTextProtocolSupport.text(item, "call_id");
        if (!StringUtils.hasText(id)) {
            id = TokenHubTextProtocolSupport.text(item, "id");
        }
        String name = TokenHubTextProtocolSupport.text(item, "name");
        String arguments = TokenHubTextProtocolSupport.text(item, "arguments");
        return new TextProviderToolCall(id, "function", name, arguments == null ? "" : arguments);
    }

    private static TextProviderUsage parseUsage(JsonNode usage) {
        if (usage == null || usage.isNull()) {
            return null;
        }
        if (!usage.isObject()) {
            throw TokenHubTextProtocolSupport.invalidResponse(null);
        }
        long prompt = TokenHubTextProtocolSupport.longValue(usage, "input_tokens");
        long completion = TokenHubTextProtocolSupport.longValue(usage, "output_tokens");
        JsonNode totalNode = usage.get("total_tokens");
        long total = totalNode == null || totalNode.isNull()
                ? prompt + completion
                : TokenHubTextProtocolSupport.longValue(usage, "total_tokens");
        JsonNode inputDetails = usage.get("input_tokens_details");
        long cached = inputDetails != null && inputDetails.isObject()
                ? TokenHubTextProtocolSupport.longValue(inputDetails, "cached_tokens")
                : 0L;
        JsonNode outputDetails = usage.get("output_tokens_details");
        long reasoning = outputDetails != null && outputDetails.isObject()
                ? TokenHubTextProtocolSupport.longValue(outputDetails, "reasoning_tokens")
                : 0L;
        return new TextProviderUsage(prompt, completion, total, cached, reasoning);
    }

    private record ResponsesInputMessage(String type, String role, String content) {
    }

    private record IndexedToolCall(int index, TextProviderToolCall call) {
    }

    private record ParsedOutput(String content, String reasoningContent, List<IndexedToolCall> toolCalls) {
    }

    private static final class ResponsesStreamState {
        private final StringBuilder content = new StringBuilder();
        private final StringBuilder reasoning = new StringBuilder();
        private final Map<Integer, ResponsesToolCallState> toolCalls = new TreeMap<>();
        private JsonNode finalResponse;
        private ParsedOutput finalOutput;
        private TextProviderUsage usage;
    }

    private static final class ResponsesToolCallState {
        private final int index;
        private String id;
        private String type = "function";
        private String name;
        private String completedArguments;
        private final StringBuilder arguments = new StringBuilder();
        private final StringBuilder emittedArguments = new StringBuilder();
        private boolean startEmitted;

        private ResponsesToolCallState(int index) {
            this.index = index;
        }
    }
}
