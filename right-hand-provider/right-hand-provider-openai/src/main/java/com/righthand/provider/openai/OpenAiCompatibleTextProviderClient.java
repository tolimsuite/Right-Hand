package com.righthand.provider.openai;

import com.righthand.provider.core.text.StreamCancellationToken;
import com.righthand.provider.core.text.StreamingTextProviderClient;
import com.righthand.provider.core.text.TextProviderClient;
import com.righthand.provider.core.text.TextProviderException;
import com.righthand.provider.core.text.TextProviderMessage;
import com.righthand.provider.core.text.TextProviderRequest;
import com.righthand.provider.core.text.TextProviderResult;
import java.io.BufferedReader;
import java.io.IOException;
import java.io.InputStream;
import java.io.InputStreamReader;
import java.nio.charset.StandardCharsets;
import java.util.List;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;
import org.springframework.web.client.ResourceAccessException;
import org.springframework.web.client.RestClient;
import org.springframework.web.client.RestClientException;
import org.springframework.web.client.RestClientResponseException;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Component
public class OpenAiCompatibleTextProviderClient implements TextProviderClient, StreamingTextProviderClient {
    public static final String PROTOCOL = "openai-compatible-text";
    private static final String DATA_PREFIX = "data:";
    private static final String STREAM_DONE = "[DONE]";
    private static final String INVALID_STREAM_MESSAGE = "Text provider returned an invalid streaming response.";

    private final RestClient restClient;
    private final ObjectMapper objectMapper;

    public OpenAiCompatibleTextProviderClient() {
        this.restClient = RestClient.create();
        this.objectMapper = new ObjectMapper();
    }

    @Override
    public String protocol() {
        return PROTOCOL;
    }

    @Override
    public TextProviderResult complete(TextProviderRequest request) {
        String endpoint = request.baseUrl().replaceAll("/+$", "") + "/chat/completions";
        OpenAiChatRequest body = new OpenAiChatRequest(
                request.modelCode(),
                request.messages().stream()
                        .map(message -> new OpenAiChatMessage(message.role(), message.content()))
                        .toList(),
                false);
        try {
            OpenAiChatResponse response = restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .headers(headers -> {
                        if (StringUtils.hasText(request.apiKey())) {
                            headers.setBearerAuth(request.apiKey());
                        }
                    })
                    .body(body)
                    .retrieve()
                    .body(OpenAiChatResponse.class);
            if (response == null || response.choices() == null || response.choices().isEmpty()
                    || response.choices().getFirst() == null
                    || response.choices().getFirst().message() == null
                    || !StringUtils.hasText(response.choices().getFirst().message().content())) {
                throw new TextProviderException("PROVIDER_EMPTY_RESULT", "Text provider returned no content.");
            }
            return new TextProviderResult(response.choices().getFirst().message().content());
        } catch (RestClientException exception) {
            throw new TextProviderException(
                    "PROVIDER_REQUEST_FAILED",
                    "Text provider request failed (" + failureDetail(exception) + ").",
                    exception,
                    isRetryable(exception));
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
        String endpoint = request.baseUrl().replaceAll("/+$", "") + "/chat/completions";
        OpenAiChatRequest body = new OpenAiChatRequest(
                request.modelCode(),
                request.messages().stream()
                        .map(message -> new OpenAiChatMessage(message.role(), message.content()))
                        .toList(),
                true);
        try {
            return restClient.post()
                    .uri(endpoint)
                    .contentType(MediaType.APPLICATION_JSON)
                    .accept(MediaType.TEXT_EVENT_STREAM)
                    .headers(headers -> {
                        if (StringUtils.hasText(request.apiKey())) {
                            headers.setBearerAuth(request.apiKey());
                        }
                    })
                    .body(body)
                    .exchange((httpRequest, response) -> {
                        if (!response.getStatusCode().is2xxSuccessful()) {
                            int status = response.getStatusCode().value();
                            throw new TextProviderException(
                                    "PROVIDER_REQUEST_FAILED",
                                    "Text provider request failed (HTTP "
                                            + status + ").",
                                    isRetryableStatus(status));
                        }
                        checkCancelled(cancellationToken);
                        return readEventStream(response.getBody(), deltaListener, cancellationToken);
                    });
        } catch (RestClientException exception) {
            checkCancelled(cancellationToken);
            throw new TextProviderException(
                    "PROVIDER_REQUEST_FAILED",
                    "Text provider request failed (" + failureDetail(exception) + ").",
                    exception,
                    isRetryable(exception));
        }
    }

    private TextProviderResult readEventStream(
            InputStream body, DeltaListener deltaListener, StreamCancellationToken cancellationToken) throws IOException {
        checkCancelled(cancellationToken);
        cancellationToken.onCancel(body::close);
        StringBuilder accumulated = new StringBuilder();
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
                        if (consumeEvent(eventData.toString(), accumulated, deltaListener, cancellationToken)) {
                            return completedStream(accumulated);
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
            if (hasEventData && consumeEvent(eventData.toString(), accumulated, deltaListener, cancellationToken)) {
                return completedStream(accumulated);
            }
        } catch (IOException exception) {
            if (cancellationToken.isCancelled() || Thread.currentThread().isInterrupted()) {
                throw cancelledStream(exception);
            }
            throw exception;
        }
        checkCancelled(cancellationToken);
        throw new TextProviderException(
                "PROVIDER_STREAM_INTERRUPTED", "Text provider stream ended before completion.");
    }

    private boolean consumeEvent(
            String payload,
            StringBuilder accumulated,
            DeltaListener deltaListener,
            StreamCancellationToken cancellationToken) {
        checkCancelled(cancellationToken);
        if (STREAM_DONE.equals(payload.trim())) {
            return true;
        }
        String delta = extractDelta(payload);
        if (!delta.isEmpty()) {
            accumulated.append(delta);
            checkCancelled(cancellationToken);
            deltaListener.onDelta(delta);
            checkCancelled(cancellationToken);
        }
        return false;
    }

    private static void checkCancelled(StreamCancellationToken cancellationToken) {
        if (cancellationToken.isCancelled() || Thread.currentThread().isInterrupted()) {
            throw cancelledStream(null);
        }
    }

    private static TextProviderException cancelledStream(Throwable cause) {
        if (cause == null) {
            return new TextProviderException(
                    "PROVIDER_STREAM_CANCELLED", "Text provider stream was cancelled.");
        }
        return new TextProviderException(
                "PROVIDER_STREAM_CANCELLED", "Text provider stream was cancelled.", cause);
    }

    private String extractDelta(String payload) {
        JsonNode chunk;
        try {
            chunk = objectMapper.readTree(payload);
        } catch (JacksonException exception) {
            throw new TextProviderException(
                    "PROVIDER_INVALID_RESPONSE", INVALID_STREAM_MESSAGE, exception);
        }
        if (chunk == null || !chunk.isObject()) {
            throw new TextProviderException("PROVIDER_INVALID_RESPONSE", INVALID_STREAM_MESSAGE);
        }
        JsonNode error = chunk.get("error");
        if (error != null && !error.isNull()) {
            throw new TextProviderException(
                    "PROVIDER_REQUEST_FAILED", "Text provider request failed (stream error).");
        }
        JsonNode choices = chunk.get("choices");
        if (choices == null || !choices.isArray() || choices.isEmpty()) {
            return "";
        }
        JsonNode choice = choices.get(0);
        if (choice == null || !choice.isObject()) {
            return "";
        }
        JsonNode delta = choice.get("delta");
        if (delta == null || !delta.isObject()) {
            return "";
        }
        JsonNode content = delta.get("content");
        if (content == null || content.isNull()) {
            return "";
        }
        if (!content.isString()) {
            throw new TextProviderException("PROVIDER_INVALID_RESPONSE", INVALID_STREAM_MESSAGE);
        }
        return content.stringValue();
    }

    private static TextProviderResult completedStream(StringBuilder accumulated) {
        if (accumulated.isEmpty()) {
            throw new TextProviderException("PROVIDER_EMPTY_RESULT", "Text provider returned no content.");
        }
        return new TextProviderResult(accumulated.toString());
    }

    private static String failureDetail(RestClientException exception) {
        if (exception instanceof RestClientResponseException response) {
            return "HTTP " + response.getStatusCode().value();
        }
        return exception.getClass().getSimpleName();
    }

    private static boolean isRetryable(RestClientException exception) {
        if (exception instanceof RestClientResponseException response) {
            return isRetryableStatus(response.getStatusCode().value());
        }
        return exception instanceof ResourceAccessException;
    }

    private static boolean isRetryableStatus(int status) {
        return status == 429 || status >= 500;
    }

    record OpenAiChatRequest(String model, List<OpenAiChatMessage> messages, boolean stream) {
    }

    record OpenAiChatMessage(String role, String content) {
    }

    record OpenAiChatResponse(List<OpenAiChatChoice> choices) {
    }

    record OpenAiChatChoice(OpenAiChatMessage message) {
    }
}
