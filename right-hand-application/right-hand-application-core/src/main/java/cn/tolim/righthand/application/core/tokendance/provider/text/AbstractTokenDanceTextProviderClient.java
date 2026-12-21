package cn.tolim.righthand.application.core.tokendance.provider.text;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.media.provider.BoundedResponseBody;
import cn.tolim.righthand.application.core.media.provider.OpenAiResponsesProtocol;
import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.media.provider.ProviderTaskResult;
import cn.tolim.righthand.application.core.media.provider.ReasoningContentSanitizer;
import cn.tolim.righthand.application.core.media.provider.TextFailureBillingPolicy;
import cn.tolim.righthand.application.core.media.provider.TextNativeToolProtocol;
import cn.tolim.righthand.application.core.media.provider.TextOutputLimitResolver;
import cn.tolim.righthand.application.core.media.provider.TextProviderClient;
import cn.tolim.righthand.application.core.media.provider.TextResponseValidationException;
import cn.tolim.righthand.application.core.media.provider.TextStreamCallbacks;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceHttpResponse;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDancePayloadSupport;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceResponseMapper;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceTransport;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.util.Collections;
import java.util.Map;

abstract class AbstractTokenDanceTextProviderClient implements TextProviderClient {
    private static final long MAX_STREAM_BODY_CHARS = 50L * 1024L * 1024L;
    private static final int MAX_STREAM_LINE_CHARS = 1024 * 1024;
    private static final int MAX_STREAM_EVENT_CHARS = 1_000_000;

    private final TokenDanceTransport transport;
    private final String protocol;
    private final String endpoint;

    protected AbstractTokenDanceTextProviderClient(TokenDanceTransport transport, String protocol, String endpoint) {
        this.transport = transport;
        this.protocol = protocol;
        this.endpoint = endpoint;
    }

    @Override
    public String protocol() {
        return protocol;
    }

    @Override
    public boolean supportsModel(String modelName) {
        return false;
    }

    @Override
    public boolean supportsNativeToolCalling() {
        return true;
    }

    @Override
    public void validateRequest(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        requireRequest(modelConfig, request);
        cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody
                .applyJsonAfterRuntimeNormalization(
                        modelConfig, buildBody(modelConfig, request, false), request, runtimeNormalization());
    }

    @Override
    public void validateProviderConfiguration(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        try {
            TokenDancePayloadSupport.requireModel(modelConfig, Collections.singleton(protocol));
            transport.validateConfiguration(
                    modelConfig, TokenDanceEndpoints.submitPath(modelConfig, endpoint), protocolHeaders());
        } catch (RuntimeException error) {
            throw TextFailureBillingPolicy.notSent(
                    error.getMessage() == null
                            ? Messages.get(
                                    "error.application_core.tokendance.provider.common.default_token_dance_transport.13")
                            : error.getMessage());
        }
    }

    @Override
    public void streamChat(AiModelConfigVo modelConfig, MediaTextGenerateRequest request, TextStreamCallbacks callbacks)
            throws IOException {
        validateProviderConfiguration(modelConfig, request);
        requireRequest(modelConfig, request);
        TextOutputLimitResolver.normalize(request, modelConfig);
        validateRequest(modelConfig, request);
        byte[] body = cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody
                .applyJsonAfterRuntimeNormalization(
                        modelConfig, buildBody(modelConfig, request, true), request, runtimeNormalization())
                .getBytes(StandardCharsets.UTF_8);
        java.util.concurrent.atomic.AtomicBoolean terminalError = new java.util.concurrent.atomic.AtomicBoolean();
        StreamState state = new StreamState(callbacks, TokenDanceToolMessages.requested(request));
        TokenDanceHttpResponse response = transport.exchangeStream(
                "POST",
                modelConfig,
                cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints.submitPath(
                        modelConfig, endpoint),
                body,
                protocolHeaders(),
                (stream, status, contentType, recoveryAction) -> {
                    callbacks.onResponseBody(stream);
                    try (BoundedResponseBody.Utf8LineReader reader = new BoundedResponseBody.Utf8LineReader(
                            stream, MAX_STREAM_BODY_CHARS, MAX_STREAM_LINE_CHARS)) {
                        StringBuilder frame = new StringBuilder();
                        String line;
                        while ((line = reader.readLine()) != null) {
                            if (line.startsWith("\uFEFF")) line = line.substring(1);
                            if (line.startsWith("data:")) {
                                String data = line.substring(5).stripLeading();
                                int separatorChars = frame.isEmpty() ? 0 : 1;
                                if ((long) frame.length() + separatorChars + data.length() > MAX_STREAM_EVENT_CHARS) {
                                    throw new BoundedResponseBody.LimitExceededException(Messages.get(
                                            "error.application_core.media.provider.bounded_response_body.5"));
                                }
                                if (separatorChars > 0) frame.append('\n');
                                frame.append(data);
                            } else if (line.isEmpty() && !frame.isEmpty()) {
                                boolean stop = state.accept(frame.toString(), recoveryAction, status);
                                frame.setLength(0);
                                if (stop) break;
                            }
                        }
                        if (!frame.isEmpty()) state.accept(frame.toString(), recoveryAction, status);
                        terminalError.set(state.failed);
                    } catch (BoundedResponseBody.LimitExceededException limit) {
                        callbacks.onError(
                                Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.4"),
                                null);
                        terminalError.set(true);
                    }
                });
        if (terminalError.get()) return;
        if (!response.isSuccessful()) {
            String audit = TokenDanceResponseMapper.auditBody(response);
            JsonNode root = TokenDanceResponseMapper.readTree(response.bodyUtf8());
            Map<String, Object> usage = TokenDanceResponseMapper.usage(root);
            String message = TokenDanceResponseMapper.errorMessage(
                    response, Messages.get("error.application_core.media.provider.provider_error_sanitizer.1"));
            callbacks.onFailure(TextFailureBillingPolicy.httpFailureEvidence(
                    response.getStatusCode(),
                    message,
                    usage,
                    TokenDanceResponseMapper.recoverySnapshot(protocol, audit)));
            return;
        }
        if (!state.completed) {
            callbacks.onError(
                    Messages.get(
                            "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.1"),
                    new ServiceException(
                            Messages.get(
                                    "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.1")));
            return;
        }
        if (state.incomplete) {
            callbacks.onError(
                    Messages.get(
                            "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.1"),
                    new ServiceException(
                            Messages.get(
                                    "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.1")));
            return;
        }
        if (state.tools != null) {
            cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem message;
            try {
                message = state.tools.finish();
            } catch (cn.tolim.righthand.application.core.media.provider.TextResponseValidationException invalid) {
                callbacks.onError(invalid.getMessage(), invalid.asException());
                return;
            }
            if (message != null) {
                if (!state.toolTurn)
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.2"));
                callbacks.onToolMessage(message);
            }
        }
        callbacks.onComplete();
    }

    @Override
    public boolean supportsNativeNonStream(MediaTextGenerateRequest request) {
        return true;
    }

    @Override
    public ProviderSubmitResult chatSync(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        validateProviderConfiguration(modelConfig, request);
        requireRequest(modelConfig, request);
        TextOutputLimitResolver.normalize(request, modelConfig);
        validateRequest(modelConfig, request);
        try {
            TokenDanceHttpResponse response = transport.exchange(
                    "POST",
                    modelConfig,
                    cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceEndpoints.submitPath(
                            modelConfig, endpoint),
                    cn.tolim.righthand.application.core.model.definition.ModelConfiguredRequestBody
                            .applyJsonAfterRuntimeNormalization(
                                    modelConfig,
                                    buildBody(modelConfig, request, false),
                                    request,
                                    runtimeNormalization())
                            .getBytes(StandardCharsets.UTF_8),
                    protocolHeaders());
            String audit = ReasoningContentSanitizer.sanitizeJson(TokenDanceResponseMapper.auditBody(response));
            JsonNode root = TokenDanceResponseMapper.readTree(response.bodyUtf8());
            if (!response.isSuccessful()
                    || root == null
                    || isErrorEvent(root)
                    || "failed".equals(root.path("status").asText())
                    || "incomplete".equals(root.path("status").asText())) {
                Map<String, Object> usage = TokenDanceResponseMapper.usage(root);
                String message = TokenDanceResponseMapper.errorMessage(
                        response, Messages.get("error.application_core.media.provider.provider_error_sanitizer.1"));
                String snapshot = TextFailureBillingPolicy.httpFailureSnapshot(
                        response.getStatusCode(),
                        message,
                        usage,
                        TokenDanceResponseMapper.recoverySnapshot(protocol, audit));
                return ProviderSubmitResult.builder()
                        .rawResponse(audit)
                        .errorDetailJson(snapshot)
                        .usage(usage)
                        .build();
            }
            if (incompleteOutput(root))
                return ProviderSubmitResult.builder()
                        .rawResponse(
                                Messages.get(
                                        "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.1"))
                        .usage(TokenDanceResponseMapper.usage(root))
                        .build();
            try {
                ProviderSubmitResult result = parseSync(response, audit);
                if (result.getToolMessage() != null && !TokenDanceToolMessages.requested(request))
                    throw new ServiceException(
                            Messages.get(
                                    "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.2"));
                return result;
            } catch (cn.tolim.righthand.application.core.media.provider.TextResponseValidationException invalid) {
                return ProviderSubmitResult.builder()
                        .rawResponse(invalid.getMessage())
                        .errorDetailJson(invalid.getTaskErrorJson())
                        .usage(TokenDanceResponseMapper.usage(root))
                        .build();
            } catch (RuntimeException exception) {
                return ProviderSubmitResult.builder()
                        .rawResponse(
                                Messages.get(
                                        "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.3"))
                        .usage(TokenDanceResponseMapper.usage(root))
                        .build();
            }
        } catch (IOException exception) {
            return ProviderSubmitResult.builder()
                    .rawResponse(Messages.get("error.application_core.media.provider.provider_error_sanitizer.1"))
                    .build();
        }
    }

    @Override
    public ProviderTaskResult query(AiModelConfigVo modelConfig, String providerTaskId) {
        return ProviderTaskResult.builder()
                .status("PROCESSING")
                .errorMessage(Messages.get(
                        "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.4"))
                .querySuccessful(Boolean.FALSE)
                .terminalConfirmed(Boolean.FALSE)
                .build();
    }

    protected abstract String buildBody(AiModelConfigVo modelConfig, MediaTextGenerateRequest request, boolean stream);

    protected final cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver.RuntimeNormalization
            runtimeNormalization() {
        if (TextNativeToolProtocol.resolve(protocol) == TextNativeToolProtocol.Shape.OPENAI_RESPONSES)
            return cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver.RuntimeNormalization
                    .OPENAI_RESPONSES;
        if (TokenDanceProtocols.ANTHROPIC_MESSAGES.equals(protocol))
            return cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver.RuntimeNormalization
                    .ANTHROPIC_MESSAGES;
        return cn.tolim.righthand.application.core.media.provider.TextReasoningOptionsResolver.RuntimeNormalization
                .OPENAI_CHAT;
    }

    protected abstract void acceptStreamEvent(JsonNode event, TextStreamCallbacks callbacks);

    protected abstract ProviderSubmitResult parseSync(TokenDanceHttpResponse response, String auditBody);

    protected Map<String, String> protocolHeaders() {
        return Collections.emptyMap();
    }

    private void requireRequest(AiModelConfigVo modelConfig, MediaTextGenerateRequest request) {
        if (modelConfig == null
                || (!TokenDanceProtocols.isTokenDance(modelConfig.getProviderCode())
                        && !OpenAiResponsesProtocol.isOfficialRoute(modelConfig))
                || !TokenDanceProtocols.matches(protocol, modelConfig.getProtocol())) {
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.4"));
        }
        if (request == null) {
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.media.provider.impl.generic_open_ai_compatible_text_provider_client.1"));
        }
        TokenDanceToolMessages.validate(modelConfig, request);
    }

    private final class StreamState {
        private final TextStreamCallbacks callbacks;
        private final TokenDanceToolMessages.Accumulator tools;
        private final boolean toolTurn;
        private boolean completed;
        private boolean failed;
        private boolean incomplete;

        private StreamState(TextStreamCallbacks callbacks, boolean toolTurn) {
            this.callbacks = callbacks;
            this.toolTurn = toolTurn;
            this.tools = toolTurn
                    ? new TokenDanceToolMessages.Accumulator(TextNativeToolProtocol.canonicalProtocol(protocol))
                    : null;
        }

        private boolean accept(String data, String recoveryAction, int httpStatus) {
            callbacks.onSseDataLine(ReasoningContentSanitizer.sanitizeJson(data));
            if ("[DONE]".equals(data)) {
                callbacks.onProtocolEndMarker();
                return true;
            }
            JsonNode event = TokenDanceResponseMapper.readTree(data);
            if (event == null || !event.isObject()) {
                if (!failed) {
                    failed = true;
                    var invalid = new TextResponseValidationException(
                            TextResponseValidationException.Reason.SSE_EVENT_INVALID, -1, -1);
                    callbacks.onError(invalid.getMessage(), invalid.asException());
                }
                return false;
            }
            callbacks.onProtocolFrame(event);
            if (failed) {
                Map<String, Object> usage = TokenDanceResponseMapper.usage(event);
                if (usage != null && !usage.isEmpty()) callbacks.onUsage(usage);
                return false;
            }
            if (isErrorEvent(event)) {
                Map<String, Object> usage = TokenDanceResponseMapper.usage(event);
                failed = true;
                TokenDanceHttpResponse error = new TokenDanceHttpResponse(
                        httpStatus, "application/json", data.getBytes(StandardCharsets.UTF_8), recoveryAction);
                String recoverySnapshot =
                        TokenDanceResponseMapper.recoverySnapshot(protocol, TokenDanceResponseMapper.auditBody(error));
                String message = TokenDanceResponseMapper.errorMessage(
                        error, Messages.get("error.application_core.media.provider.provider_error_sanitizer.1"));
                callbacks.onFailure(
                        TextFailureBillingPolicy.httpFailureEvidence(httpStatus, message, usage, recoverySnapshot));
                return true;
            }
            JsonNode lateDelta = event.path("choices").path(0).path("delta");
            if (completed
                    && (lateDelta.path("tool_calls").size() > 0
                            || !lateDelta.path("content").asText("").isEmpty()
                            || !lateDelta.path("reasoning_content").asText("").isEmpty())) {
                Map<String, Object> usage = TokenDanceResponseMapper.usage(event);
                if (usage != null && !usage.isEmpty()) callbacks.onUsage(usage);
                failed = true;
                var invalid = new TextResponseValidationException(
                        TextResponseValidationException.Reason.SSE_EVENT_AFTER_FINISH, -1, -1);
                callbacks.onError(invalid.getMessage(), invalid.asException());
                return false;
            }
            acceptStreamEvent(event, callbacks);
            if (!toolTurn
                    && (!event.path("choices")
                                            .path(0)
                                            .path("delta")
                                            .path("tool_calls")
                                            .isMissingNode()
                                    && event.path("choices")
                                                    .path(0)
                                                    .path("delta")
                                                    .path("tool_calls")
                                                    .size()
                                            > 0
                            || "tool_use"
                                    .equals(event.path("content_block")
                                            .path("type")
                                            .asText())
                            || "response.completed".equals(event.path("type").asText())
                                    && TokenDanceToolMessages.sync(event.path("response"), protocol) != null))
                throw new ServiceException(Messages.get(
                        "error.application_core.tokendance.provider.text.abstract_token_dance_text_provider_client.2"));
            if (tools != null) tools.accept(event);
            incomplete |= incompleteOutput(event);
            String type = event.path("type").asText();
            if ("response.completed".equals(type)
                            && TextNativeToolProtocol.resolve(protocol) == TextNativeToolProtocol.Shape.OPENAI_RESPONSES
                    || "message_stop".equals(type)
                            && cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols
                                    .ANTHROPIC_MESSAGES
                                    .equals(protocol)) {
                completed = true;
                return true;
            }
            String finish = event.path("choices").path(0).path("finish_reason").asText();
            if (cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols
                            .OPENAI_CHAT_COMPLETIONS
                            .equals(protocol)
                    && ("stop".equals(finish) || "tool_calls".equals(finish))) completed = true;
            return false;
        }
    }

    private static boolean isErrorEvent(JsonNode event) {
        String type = event.path("type").asText();
        return event.hasNonNull("error")
                || "error".equals(type)
                || "response.failed".equals(type)
                || "response.incomplete".equals(type)
                || event.path("response").hasNonNull("error")
                || "failed".equals(event.path("response").path("status").asText())
                || "incomplete".equals(event.path("response").path("status").asText());
    }

    private static boolean incompleteOutput(JsonNode root) {
        String finish = root.path("choices").path(0).path("finish_reason").asText();
        String stop = root.path("stop_reason")
                .asText(root.path("delta").path("stop_reason").asText());
        return "length".equals(finish)
                || "content_filter".equals(finish)
                || "max_tokens".equals(stop)
                || "model_context_window_exceeded".equals(stop);
    }
}
