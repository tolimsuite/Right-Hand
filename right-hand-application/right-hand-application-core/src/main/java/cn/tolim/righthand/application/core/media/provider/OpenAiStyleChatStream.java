package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.tokendance.provider.common.TokenDanceProtocols;
import cn.tolim.righthand.application.core.tokendance.provider.text.TokenDanceToolMessages;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.net.URI;
import java.net.http.HttpClient;
import java.net.http.HttpRequest;
import java.net.http.HttpResponse;
import java.nio.charset.StandardCharsets;
import java.time.Duration;
import java.util.HashMap;
import java.util.Map;
import java.util.Objects;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.concurrent.atomic.AtomicReference;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

@Slf4j
public final class OpenAiStyleChatStream {

    private static final int HTTP_STREAM_TIMEOUT_MINUTES = 10;

    private static final int MAX_STREAM_BODY_BYTES = 50 * 1024 * 1024;
    private static final int MAX_ERROR_BODY_BYTES = 64 * 1024;

    private static final ObjectMapper MAPPER = new ObjectMapper();

    public static void validateRequestConfiguration(
            String url, String apiKey, String authHeader, String authPrefix, Map<String, String> extraHeaders) {
        buildJsonRequest(url, apiKey, authHeader, authPrefix, extraHeaders, "{}", false);
    }

    private static final HttpClient SHARED_HTTP_CLIENT = HttpClient.newBuilder()
            .version(HttpClient.Version.HTTP_1_1)
            .connectTimeout(Duration.ofMinutes(HTTP_STREAM_TIMEOUT_MINUTES))
            .build();

    private OpenAiStyleChatStream() {}

    static HttpResponse<Object> openEventResponse(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String body)
            throws IOException {
        try {
            return cn.tolim.righthand.application.core.model.requestlog.ModelRequestLogCapture.send(
                    SHARED_HTTP_CLIENT,
                    buildJsonRequest(url, apiKey, authHeader, authPrefix, extraHeaders, body, true),
                    BoundedResponseBody.inputStreamOrError(MAX_ERROR_BODY_BYTES));
        } catch (InterruptedException interrupted) {
            Thread.currentThread().interrupt();
            throw new java.io.InterruptedIOException(
                    Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.1"));
        }
    }

    public static ProviderSubmitResult postJsonSync(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody) {
        return postJsonSync(url, apiKey, authHeader, authPrefix, extraHeaders, jsonBody, false);
    }

    public static ProviderSubmitResult postJsonSync(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody,
            boolean allowTools) {
        return postJsonSync(url, apiKey, authHeader, authPrefix, extraHeaders, jsonBody, allowTools, false);
    }

    public static ProviderSubmitResult postJsonSync(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody,
            boolean allowTools,
            boolean completions) {
        HttpClient client = SHARED_HTTP_CLIENT;
        HttpRequest req;
        try {
            req = buildJsonRequest(url, apiKey, authHeader, authPrefix, extraHeaders, jsonBody, false);
        } catch (IllegalArgumentException badConfig) {
            log.error(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.1", url, badConfig.getMessage()));
            return TextFailureBillingPolicy.notSentEvidence(
                            Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.3"))
                    .toSubmitResult();
        }
        HttpResponse<BoundedResponseBody.Utf8Read> resp;
        try {
            resp = cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.send(
                    client, req, BoundedResponseBody.utf8(MAX_STREAM_BODY_BYTES, MAX_ERROR_BODY_BYTES));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.error(Messages.get("log.application_core.media.provider.open_ai_style_chat_stream.2", url), e);
            return ProviderSubmitResult.builder()
                    .rawResponse(
                            Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.2"))
                    .build();
        } catch (IOException e) {
            log.error(Messages.get("log.application_core.media.provider.open_ai_style_chat_stream.3", url), e);
            return ProviderSubmitResult.builder().rawResponse(e.getMessage()).build();
        }
        BoundedResponseBody.Utf8Read responseBody = resp.body();
        String body = responseBody.body();
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            log.error(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.4",
                    url,
                    resp.statusCode(),
                    body.length()));
            String safeMessage =
                    responseBody.complete() ? ProviderErrorSanitizer.fromHttp(resp.statusCode(), body) : "上游错误响应过大";
            Map<String, Object> usage = responseBody.complete() ? parseUsageSafely(body) : null;
            return TextFailureBillingPolicy.httpFailureEvidence(
                            resp.statusCode(), safeMessage, usage, responseBody.complete())
                    .withResponseMetadata(resp)
                    .toSubmitResult();
        }
        if (!responseBody.complete()) {
            log.error(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.5",
                    url,
                    body.length(),
                    MAX_STREAM_BODY_BYTES));
            return ProviderSubmitResult.builder()
                    .rawResponse(Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.4"))
                    .build();
        }
        Map<String, Object> observedUsage = null;
        try {
            JsonNode root = MAPPER.readTree(body);
            Map<String, Object> usage = parseUsageFromRoot(root);
            observedUsage = usage;
            JsonNode choices = root.path("choices");
            if (choices.isArray() && !choices.isEmpty()) {
                JsonNode choice = choices.get(0);
                String finishReason = textOrNull(choice.get("finish_reason"));
                String finishError = TextFinishReasonSupport.openAiFailureMessage(finishReason);
                JsonNode message = choice.path("message");
                if (hasToolCall(message) && !allowTools) {
                    finishError = "生成方式不支持";
                }
                if (allowTools && "tool_calls".equals(finishReason)) finishError = null;
                if (finishError != null) {
                    log.info(Messages.get(
                            "log.application_core.media.provider.open_ai_style_chat_stream.6",
                            url,
                            finishReason,
                            usage));
                    if (TextFinishReasonSupport.isRecognizedOpenAiFinish(finishReason)) {
                        var failure = TextFinishReasonSupport.isRecoverableOpenAiOutputFailure(finishReason)
                                ? TextFailureBillingPolicy.completedInvalidResponse(finishError, null, usage)
                                : TextFailureBillingPolicy.completedResponseFailure(finishError, usage);
                        return failure.withResponseMetadata(resp).toSubmitResult();
                    }
                    return ProviderSubmitResult.builder()
                            .rawResponse(finishError)
                            .usage(usage)
                            .build();
                }
                String text = textOrNull(message.get("content"));
                if (completions && message.isMissingNode()) text = textOrNull(choice.get("text"));
                String reasoning = textOrNull(message.get("reasoning_content"));
                log.info(Messages.get(
                        "log.application_core.media.provider.open_ai_style_chat_stream.7",
                        url,
                        StringUtils.isNotBlank(text),
                        StringUtils.isNotBlank(reasoning),
                        usage));
                if (StringUtils.isBlank(text) && !(allowTools && hasToolCall(message))) {
                    if ("stop".equalsIgnoreCase(StringUtils.trimToEmpty(finishReason)))
                        return TextFailureBillingPolicy.completedEmptyResponse(usage)
                                .withResponseMetadata(resp)
                                .toSubmitResult();
                    return ProviderSubmitResult.builder()
                            .rawResponse(
                                    Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.5"))
                            .usage(usage.isEmpty() ? null : usage)
                            .build();
                }
                return ProviderSubmitResult.builder()
                        .directText(text)
                        .directReasoning(reasoning)
                        .toolMessage(allowTools ? chatToolContext(root, text, reasoning) : null)
                        .rawResponse(truncateRaw(ReasoningContentSanitizer.sanitizeJson(body)))
                        .usage(usage.isEmpty() ? null : usage)
                        .build();
            }
            log.info(Messages.get("log.application_core.media.provider.open_ai_style_chat_stream.8", url, usage));
            return ProviderSubmitResult.builder()
                    .rawResponse(Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.6"))
                    .usage(usage.isEmpty() ? null : usage)
                    .build();
        } catch (TextResponseValidationException invalid) {
            return TextFailureBillingPolicy.completedInvalidResponse(
                            invalid.getMessage(), invalid.getTaskErrorJson(), observedUsage)
                    .withResponseMetadata(resp)
                    .toSubmitResult();
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.9",
                    url,
                    body.length(),
                    e.getClass().getSimpleName()));
            return ProviderSubmitResult.builder()
                    .directText(null)
                    .rawResponse(Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.7"))
                    .usage(observedUsage == null || observedUsage.isEmpty() ? null : observedUsage)
                    .build();
        }
    }

    static Map<String, Object> parseUsageFromRoot(JsonNode root) {
        Map<String, Object> usage = new HashMap<>();
        JsonNode usageNode = root.path("usage");
        if (!usageNode.isObject()) {
            return usage;
        }
        Integer inputTokens = firstNonNegativeInt(usageNode, "prompt_tokens", "input_tokens");
        Integer outputTokens = firstNonNegativeInt(usageNode, "completion_tokens", "output_tokens");
        Integer totalTokens = firstNonNegativeInt(usageNode, "total_tokens");
        if (inputTokens != null) {
            usage.put("prompt_tokens", inputTokens);
            usage.put("input_tokens", inputTokens);
        }
        if (outputTokens != null) {
            usage.put("completion_tokens", outputTokens);
            usage.put("output_tokens", outputTokens);
        }
        if (totalTokens != null) {
            usage.put("total_tokens", totalTokens);
        } else if (inputTokens != null && outputTokens != null) {
            usage.put("total_tokens", saturatedAdd(inputTokens, outputTokens));
        }
        JsonNode promptDetails = usageNode.get("prompt_tokens_details");
        boolean promptDetailsObject = promptDetails != null && promptDetails.isObject();
        ParsedTokenField detailCached = parseTokenField(promptDetails, "cached_tokens", "cache_read_tokens");
        ParsedTokenField rootCacheHit = parseTokenField(usageNode, "prompt_cache_hit_tokens");
        Integer cachedTokens = rootCacheHit.value() != null ? rootCacheHit.value() : detailCached.value();
        boolean cachedConflict = rootCacheHit.value() != null
                && detailCached.value() != null
                && !Objects.equals(rootCacheHit.value(), detailCached.value());
        ParsedTokenField directCacheWrite =
                parseTokenField(promptDetails, "cache_write_tokens", "cached_tokens_written");
        JsonNode cacheCreation = promptDetailsObject ? promptDetails.get("cache_creation") : null;
        ParsedTokenField cacheCreationTokens =
                parseTokenField(cacheCreation, "cache_creation_input_tokens", "ephemeral_5m_input_tokens");
        boolean cacheCreationInvalid = cacheCreation != null
                && (!cacheCreation.isObject() || !cacheCreationTokens.present() || cacheCreationTokens.invalid());
        Integer cacheWriteTokens = directCacheWrite.value();
        if (cacheCreationTokens.value() != null) {
            cacheWriteTokens = cacheWriteTokens == null
                    ? cacheCreationTokens.value()
                    : Math.max(cacheWriteTokens, cacheCreationTokens.value());
        }
        if (!directCacheWrite.present()
                && cacheCreation == null
                && promptDetailsObject
                && detailCached.value() != null
                && !detailCached.invalid()) {
            cacheWriteTokens = 0;
        }
        ParsedTokenField rootCacheMiss = parseTokenField(usageNode, "prompt_cache_miss_tokens");
        Integer uncachedTokens = rootCacheMiss.value();
        boolean rootBuckets = rootCacheHit.present()
                && rootCacheMiss.present()
                && !rootCacheHit.invalid()
                && !rootCacheMiss.invalid()
                && !cachedConflict
                && inputTokens != null
                && cachedTokens != null
                && uncachedTokens != null
                && (long) cachedTokens + uncachedTokens == inputTokens;
        if (rootBuckets && !directCacheWrite.present() && cacheCreation == null) {
            cacheWriteTokens = 0;
            usage.put("cache_write_input_tokens", 0);
        }
        JsonNode completionDetails = usageNode.path("completion_tokens_details");
        Integer reasoningTokens = firstNonNegativeInt(completionDetails, "reasoning_tokens");
        if (cachedTokens != null) {
            usage.put("cached_input_tokens", cachedTokens);
            usage.put("cache_read_input_tokens", cachedTokens);
        }
        if (cacheWriteTokens != null) {
            usage.put("cache_write_input_tokens", cacheWriteTokens);
        }
        boolean inputBucketFieldsValid = (promptDetailsObject || rootBuckets)
                && !detailCached.invalid()
                && !rootCacheHit.invalid()
                && !rootCacheMiss.invalid()
                && !directCacheWrite.invalid()
                && !cacheCreationInvalid
                && !cachedConflict;
        boolean inputBucketsConsistent = inputBucketFieldsValid
                && inputTokens != null
                && cachedTokens != null
                && cacheWriteTokens != null
                && (long) cachedTokens + cacheWriteTokens <= inputTokens;
        if (uncachedTokens != null) {
            usage.put("uncached_input_tokens", uncachedTokens);
            inputBucketsConsistent =
                    inputBucketsConsistent && (long) uncachedTokens + cachedTokens + cacheWriteTokens == inputTokens;
        } else if (inputBucketsConsistent) {
            usage.put("uncached_input_tokens", inputTokens - cachedTokens - cacheWriteTokens);
        }
        boolean outputBucketsConsistent =
                outputTokens != null && reasoningTokens != null && reasoningTokens <= outputTokens;
        if (reasoningTokens != null) {
            usage.put("reasoning_tokens", reasoningTokens);
        }
        if (outputBucketsConsistent) {
            usage.put("visible_output_tokens", outputTokens - reasoningTokens);
        }
        if (usage.isEmpty()) {
            return usage;
        }
        usage.put("provider_usage_captured", inputTokens != null && outputTokens != null);
        usage.put("input_usage_complete", inputTokens != null);
        usage.put("output_usage_complete", outputTokens != null);
        usage.put("input_token_buckets_complete", inputBucketsConsistent);
        usage.put("output_token_buckets_complete", outputBucketsConsistent);
        return usage;
    }

    private static Integer firstNonNegativeInt(JsonNode node, String... names) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return null;
        }
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value != null && value.isIntegralNumber() && value.canConvertToLong()) {
                long tokens = value.asLong();
                if (tokens >= 0L) {
                    return tokens > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) tokens;
                }
            }
        }
        return null;
    }

    private static ParsedTokenField parseTokenField(JsonNode node, String... names) {
        if (node == null || node.isMissingNode() || node.isNull()) {
            return new ParsedTokenField(null, false, false);
        }
        Integer parsed = null;
        boolean present = false;
        boolean invalid = false;
        for (String name : names) {
            JsonNode value = node.get(name);
            if (value == null) {
                continue;
            }
            present = true;
            if (!value.isIntegralNumber() || !value.canConvertToLong()) {
                invalid = true;
                continue;
            }
            long tokens = value.asLong();
            if (tokens < 0L || tokens > Integer.MAX_VALUE) {
                invalid = true;
                continue;
            }
            int normalized = (int) tokens;
            if (parsed != null && !Objects.equals(parsed, normalized)) {
                invalid = true;
            } else {
                parsed = normalized;
            }
        }
        return new ParsedTokenField(parsed, present, invalid);
    }

    private record ParsedTokenField(Integer value, boolean present, boolean invalid) {}

    private static int saturatedAdd(int left, int right) {
        long sum = (long) left + right;
        return sum > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) sum;
    }

    private static String truncateRaw(String raw) {
        if (raw == null) {
            return null;
        }
        return raw.length() > 100_000 ? raw.substring(0, 100_000) + "\n...[truncated]" : raw;
    }

    public static void postSseStream(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody,
            TextStreamCallbacks callbacks)
            throws IOException {
        postSseStream(url, apiKey, authHeader, authPrefix, extraHeaders, jsonBody, callbacks, false);
    }

    public static void postSseStream(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody,
            TextStreamCallbacks callbacks,
            boolean allowTools)
            throws IOException {
        postSseStream(url, apiKey, authHeader, authPrefix, extraHeaders, jsonBody, callbacks, allowTools, false);
    }

    public static void postSseStream(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody,
            TextStreamCallbacks callbacks,
            boolean allowTools,
            boolean completions)
            throws IOException {
        TokenDanceToolMessages.Accumulator tools = allowTools
                ? new TokenDanceToolMessages.Accumulator(
                        TokenDanceProtocols.OPENAI_CHAT_COMPLETIONS, TokenDanceToolMessages.DEEPSEEK_TURN_CHARS)
                : null;
        HttpClient client = SHARED_HTTP_CLIENT;
        HttpRequest req;
        try {
            req = buildJsonRequest(url, apiKey, authHeader, authPrefix, extraHeaders, jsonBody, true);
        } catch (IllegalArgumentException badConfig) {
            log.error(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.10", url, badConfig.getMessage()));
            callbacks.onFailure(TextFailureBillingPolicy.notSentEvidence(
                    Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.3")));
            return;
        }
        HttpResponse<Object> resp;
        try {
            resp = cn.tolim.righthand.application.core.media.provider.TextExecutionTransportScope.send(
                    client, req, BoundedResponseBody.inputStreamOrError(MAX_ERROR_BODY_BYTES));
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            callbacks.onError(
                    Messages.get("error.application_core.media.provider.impl.gemini_image_provider_client.2"), e);
            return;
        } catch (IOException transport) {
            throw TextTransportFailure.capture(transport, "RESPONSE_HEADERS", null);
        }
        if (resp.statusCode() < 200 || resp.statusCode() >= 300) {
            BoundedResponseBody.Utf8Read errorBody = BoundedResponseBody.requireRead(resp.body());
            String errBody = errorBody.body();
            log.error(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.11",
                    url,
                    resp.statusCode(),
                    StringUtils.length(errBody)));
            String safeMessage =
                    errorBody.complete() ? ProviderErrorSanitizer.fromHttp(resp.statusCode(), errBody) : "上游错误响应过大";
            Map<String, Object> usage = errorBody.complete() ? parseUsageSafely(errBody) : null;
            callbacks.onFailure(TextFailureBillingPolicy.httpFailureEvidence(
                            resp.statusCode(), safeMessage, usage, errorBody.complete())
                    .withResponseMetadata(resp));
            return;
        }
        try (var responseBody = new TextResponseDeadline(
                BoundedResponseBody.requireInputStream(resp.body()),
                Duration.ofMinutes(HTTP_STREAM_TIMEOUT_MINUTES).toMillis())) {
            callbacks.onResponseBody(responseBody);
            AtomicBoolean sawDone = new AtomicBoolean(false);
            AtomicBoolean sawNormalFinish = new AtomicBoolean(false);
            AtomicReference<String> terminalFailure = new AtomicReference<>();
            AtomicReference<String> terminalFinishReason = new AtomicReference<>();
            AtomicReference<Map<String, Object>> observedUsage = new AtomicReference<>();
            AtomicBoolean fatal = new AtomicBoolean(false);
            try (BoundedResponseBody.Utf8LineReader reader = new BoundedResponseBody.Utf8LineReader(
                    responseBody, MAX_STREAM_BODY_BYTES, MAX_STREAM_BODY_BYTES)) {
                String data;
                while ((data = readDataEvent(reader)) != null) {
                    callbacks.onSseDataLine(ReasoningContentSanitizer.sanitizeJson(data));
                    if ("[DONE]".equals(data)) {
                        callbacks.onProtocolEndMarker();
                        sawDone.set(true);
                        break;
                    }
                    if (fatal.get()) {
                        Map<String, Object> usage = parseUsageSafely(data);
                        if (usage != null && !usage.isEmpty()) {
                            observedUsage.updateAndGet(previous -> ProviderUsageSupport.merge(previous, usage));
                            callbacks.onUsage(usage);
                        }
                        continue;
                    }
                    if (!emitDeltasFromChunk(
                            data,
                            callbacks,
                            sawNormalFinish,
                            terminalFailure,
                            tools,
                            completions,
                            observedUsage,
                            terminalFinishReason)) {
                        fatal.set(true);
                    }
                }
            } catch (BoundedResponseBody.LimitExceededException limit) {
                log.error(Messages.get(
                        "log.application_core.media.provider.open_ai_style_chat_stream.12",
                        url,
                        MAX_STREAM_BODY_BYTES,
                        limit.getMessage()));
                callbacks.onError(
                        Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.4"), null);
                fatal.set(true);
            }
            if (!fatal.get() && terminalFailure.get() != null) {
                if (sawNormalFinish.get()
                        || TextFinishReasonSupport.isRecognizedOpenAiFinish(terminalFinishReason.get())) {
                    var failure = TextFinishReasonSupport.isRecoverableOpenAiOutputFailure(terminalFinishReason.get())
                            ? TextFailureBillingPolicy.completedInvalidResponse(
                                    terminalFailure.get(), null, observedUsage.get())
                            : TextFailureBillingPolicy.completedResponseFailure(
                                    terminalFailure.get(), observedUsage.get());
                    callbacks.onFailure(failure);
                } else callbacks.onError(terminalFailure.get(), null);
                fatal.set(true);
            }
            if (!fatal.get() && !sawNormalFinish.get()) {
                log.warn(Messages.get(
                        "log.application_core.media.provider.open_ai_style_chat_stream.13", url, sawDone.get()));
                ServiceException interrupted = new ServiceException(
                        Messages.get("error.application_core.media.provider.open_ai_style_chat_stream.2"));
                interrupted.setTaskErrorJson(
                        TaskErrorSnapshot.write(TaskErrorResult.of(TaskErrorCode.UPSTREAM_STREAM_INTERRUPTED)));
                callbacks.onError(interrupted.getMessage(), interrupted);
                fatal.set(true);
            }
            if (!fatal.get()) {
                if (!sawDone.get()) {
                    log.info(Messages.get("log.application_core.media.provider.open_ai_style_chat_stream.14"));
                }
                if (tools != null) {
                    cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem toolMessage;
                    try {
                        toolMessage = tools.finishChatTurn();
                    } catch (TextResponseValidationException invalid) {
                        callbacks.onFailure(TextFailureBillingPolicy.completedInvalidResponse(
                                invalid.getMessage(), invalid.getTaskErrorJson(), observedUsage.get()));
                        return;
                    } catch (cn.tolim.righthand.support.exception.ServiceException invalid) {
                        var failure = new TextResponseValidationException(
                                TextResponseValidationException.Reason.TOOL_RECEIPT_INVALID, -1, -1);
                        callbacks.onFailure(TextFailureBillingPolicy.completedInvalidResponse(
                                failure.getMessage(), failure.getTaskErrorJson(), observedUsage.get()));
                        return;
                    }
                    if (!TokenDanceToolMessages.hasCalls(toolMessage)
                            && StringUtils.isBlank(toolMessage.getContent())) {
                        callbacks.onFailure(TextFailureBillingPolicy.completedEmptyResponse(observedUsage.get()));
                        return;
                    }
                    if (toolMessage != null) callbacks.onToolMessage(toolMessage);
                }
                callbacks.onComplete();
            }
        } catch (IOException transport) {
            throw TextTransportFailure.capture(transport, "RESPONSE_BODY", resp);
        }
    }

    private static Map<String, Object> parseUsageSafely(String body) {
        if (StringUtils.isBlank(body)) {
            return null;
        }
        try {
            Map<String, Object> usage = parseUsageFromRoot(MAPPER.readTree(body));
            return usage == null || usage.isEmpty() ? null : usage;
        } catch (Exception ignored) {
            return null;
        }
    }

    private static String readDataEvent(BoundedResponseBody.Utf8LineReader reader) throws IOException {
        String first = null;
        StringBuilder multiple = null;
        String line;
        while ((line = reader.readLine()) != null) {
            if (line.startsWith("\uFEFF")) line = line.substring(1);
            if (line.isEmpty() && first != null) break;
            if (!line.startsWith("data:")) continue;
            String value = line.substring(5).stripLeading();
            if (first == null) first = value;
            else {
                if (multiple == null) multiple = new StringBuilder(first);
                if ((long) multiple.length() + 1 + value.length() > MAX_STREAM_BODY_BYTES)
                    throw new BoundedResponseBody.LimitExceededException(
                            Messages.get("error.application_core.media.provider.bounded_response_body.5"));
                multiple.append('\n').append(value);
            }
        }
        return first == null ? null : (multiple == null ? first : multiple.toString()).trim();
    }

    private static boolean emitDeltasFromChunk(
            String dataJson,
            TextStreamCallbacks callbacks,
            AtomicBoolean sawNormalFinish,
            AtomicReference<String> terminalFailure,
            TokenDanceToolMessages.Accumulator tools,
            boolean completions,
            AtomicReference<Map<String, Object>> observedUsage,
            AtomicReference<String> terminalFinishReason) {
        if (StringUtils.isBlank(dataJson)) {
            return true;
        }
        try {
            JsonNode root = MAPPER.readTree(dataJson);
            callbacks.onProtocolFrame(root);
            JsonNode usageNode = root.path("usage");
            if (!usageNode.isMissingNode() && !usageNode.isNull()) {
                Map<String, Object> usage = parseUsageFromRoot(root);
                if (!usage.isEmpty()) {
                    observedUsage.updateAndGet(previous -> ProviderUsageSupport.merge(previous, usage));
                    callbacks.onUsage(usage);
                }
            }
            JsonNode terminalDelta = root.path("choices").path(0).path("delta");
            if (sawNormalFinish.get()
                    && (StringUtils.isNotEmpty(textOrNull(terminalDelta.get("content")))
                            || StringUtils.isNotEmpty(textOrNull(terminalDelta.get("reasoning_content")))
                            || hasToolCall(terminalDelta)))
                throw new TextResponseValidationException(
                        TextResponseValidationException.Reason.SSE_EVENT_AFTER_FINISH, -1, -1);
            if (tools != null) tools.accept(root);

            JsonNode choices = root.path("choices");
            if (choices.isArray() && !choices.isEmpty()) {
                JsonNode choice = choices.get(0);
                JsonNode finishNode = choice.get("finish_reason");
                JsonNode delta = choice.path("delta");
                if (hasToolCall(delta) && tools == null) {
                    terminalFailure.compareAndSet(null, "生成方式不支持");
                }
                if (finishNode != null && !finishNode.isNull()) {
                    String finishReason = finishNode.isTextual() ? finishNode.asText() : finishNode.toString();
                    if (StringUtils.isNotBlank(finishReason) && !"null".equalsIgnoreCase(finishReason.trim())) {
                        String finishError = TextFinishReasonSupport.openAiFailureMessage(finishReason);
                        if (tools != null && "tool_calls".equals(finishReason)) finishError = null;
                        if (finishError != null) {
                            log.info(Messages.get(
                                    "log.application_core.media.provider.open_ai_style_chat_stream.15", finishReason));
                            terminalFailure.compareAndSet(null, finishError);
                            terminalFinishReason.set(finishReason);
                        } else {
                            sawNormalFinish.set(true);
                        }
                    }
                }
                if (terminalFailure.get() != null) {
                    return true;
                }
                String content = textOrNull(delta.get("content"));
                if (completions && delta.isMissingNode()) content = textOrNull(choice.get("text"));
                if (StringUtils.isNotEmpty(content)) {
                    callbacks.onDelta(content);
                }
                String reasoning = textOrNull(delta.get("reasoning_content"));
                if (StringUtils.isNotEmpty(reasoning)) callbacks.onProviderReasoningDelta(reasoning);
            }

            return true;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.open_ai_style_chat_stream.16",
                    dataJson.length(),
                    e.getClass().getSimpleName()));
            var failure = e instanceof TextResponseValidationException known
                    ? known
                    : new TextResponseValidationException(
                            TextResponseValidationException.Reason.SSE_EVENT_INVALID, -1, -1);
            callbacks.onError(failure.getMessage(), failure.asException());
            return false;
        }
    }

    private static String textOrNull(JsonNode n) {
        if (n == null || n.isNull()) {
            return null;
        }
        if (n.isTextual()) {
            return n.asText();
        }
        return n.toString();
    }

    private static cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem
            chatToolContext(JsonNode root, String content, String reasoning) {
        var message = TokenDanceToolMessages.sync(root, TokenDanceProtocols.OPENAI_CHAT_COMPLETIONS);
        if (message == null) {
            message = new cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest.TextMessageItem();
            message.setRole("assistant");
            message.setContent(content);
        }
        message.setReasoningContent(reasoning == null ? "" : reasoning);
        return message;
    }

    private static boolean hasToolCall(JsonNode messageOrDelta) {
        if (messageOrDelta == null || messageOrDelta.isMissingNode() || messageOrDelta.isNull()) {
            return false;
        }
        JsonNode toolCalls = messageOrDelta.get("tool_calls");
        JsonNode functionCall = messageOrDelta.get("function_call");
        return toolCalls != null && !toolCalls.isNull() && !toolCalls.isEmpty()
                || functionCall != null && !functionCall.isNull() && !functionCall.isEmpty();
    }

    private static HttpRequest buildJsonRequest(
            String url,
            String apiKey,
            String authHeader,
            String authPrefix,
            Map<String, String> extraHeaders,
            String jsonBody,
            boolean accessSse) {
        String effectiveAuthHeader =
                StringUtils.isNotBlank(authHeader) ? authHeader.trim() : HttpConstants.HEADER_AUTHORIZATION;
        String effectivePrefix = (authPrefix == null) ? HttpConstants.AUTH_BEARER_PREFIX : authPrefix;
        String authValue = effectivePrefix + StringUtils.defaultString(apiKey);

        HttpRequest.Builder builder = HttpRequest.newBuilder()
                .uri(URI.create(url))
                .timeout(Duration.ofMinutes(HTTP_STREAM_TIMEOUT_MINUTES))
                .header(effectiveAuthHeader, authValue)
                .header(HttpConstants.HEADER_CONTENT_TYPE, HttpConstants.CONTENT_TYPE_JSON);
        if (accessSse) {
            builder.header(HttpConstants.HEADER_ACCEPT, HttpConstants.ACCEPT_TEXT_EVENT_STREAM);
        }
        if (extraHeaders != null && !extraHeaders.isEmpty()) {
            for (Map.Entry<String, String> entry : extraHeaders.entrySet()) {
                String name = entry.getKey();
                String value = entry.getValue();
                if (StringUtils.isBlank(name) || value == null) {
                    continue;
                }
                if (effectiveAuthHeader.equalsIgnoreCase(name)
                        || HttpConstants.HEADER_CONTENT_TYPE.equalsIgnoreCase(name)
                        || HttpConstants.HEADER_ACCEPT.equalsIgnoreCase(name)) {
                    log.warn(Messages.get("log.application_core.media.provider.open_ai_style_chat_stream.17", name));
                    continue;
                }
                builder.header(name, value);
            }
        }
        return builder.POST(HttpRequest.BodyPublishers.ofString(jsonBody, StandardCharsets.UTF_8))
                .build();
    }
}
