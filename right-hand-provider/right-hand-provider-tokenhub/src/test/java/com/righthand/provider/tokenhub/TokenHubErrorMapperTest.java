package com.righthand.provider.tokenhub;

import static org.assertj.core.api.Assertions.assertThat;

import com.righthand.provider.core.text.TextProviderException;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.params.ParameterizedTest;
import org.junit.jupiter.params.provider.CsvSource;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

class TokenHubErrorMapperTest {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @ParameterizedTest(name = "HTTP {0}, code {1} -> {2} (retryable={3})")
    @CsvSource({
            "401, 401002, TOKENHUB_AUTH_FAILED, false",
            "401, 401001, TOKENHUB_AUTH_FAILED, false",
            "403, 403002, TOKENHUB_PERMISSION_DENIED, false",
            "403, 403004, TOKENHUB_INSUFFICIENT_BALANCE, false",
            "400, 401007, TOKENHUB_INSUFFICIENT_BALANCE, false",
            "400, 401008, TOKENHUB_INSUFFICIENT_BALANCE, false",
            "400, 400004, TOKENHUB_MODEL_NOT_FOUND, false",
            "400, 401006, TOKENHUB_MODEL_NOT_FOUND, false",
            "400, 400005, TOKENHUB_MODEL_NOT_FOUND, false",
            "400, 400001, TOKENHUB_INVALID_REQUEST, false",
            "400, 429001, TOKENHUB_RATE_LIMITED, true",
            "400, 451001, TOKENHUB_CONTENT_FILTERED, false",
            "400, 500001, TOKENHUB_UPSTREAM_UNAVAILABLE, true",
            "429, 429001, TOKENHUB_RATE_LIMITED, true",
            "451, 451001, TOKENHUB_CONTENT_FILTERED, false",
            "503, 503001, TOKENHUB_UPSTREAM_UNAVAILABLE, true",
            "418, 418001, TOKENHUB_REQUEST_FAILED, false"
    })
    void mapsStatusAndCodeToStableFailure(int status, String code, String expectedCode, boolean expectedRetryable) {
        TextProviderException exception = TokenHubErrorMapper.fromHttpResponse(
                status, errorBody(code, "safe error message"), null);

        assertThat(exception.code()).isEqualTo(expectedCode);
        assertThat(exception.retryable()).isEqualTo(expectedRetryable);
        assertThat(exception.getMessage())
                .contains("HTTP " + status)
                .contains("code " + code)
                .contains("request_id req-test")
                .contains("safe error message");
    }

    @Test
    void mapsHttp402WithoutErrorBodyToInsufficientBalance() {
        TextProviderException exception = TokenHubErrorMapper.fromHttpResponse(402, "", null);

        assertThat(exception.code()).isEqualTo("TOKENHUB_INSUFFICIENT_BALANCE");
        assertThat(exception.retryable()).isFalse();
        assertThat(exception.getMessage()).isEqualTo("TokenHub request failed (HTTP 402).");
    }

    @Test
    void mapsNonJsonErrorBodyByStatusWithoutLeakingBody() {
        TextProviderException exception = TokenHubErrorMapper.fromHttpResponse(
                502, "<html>secret-response-body</html>", null);

        assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage())
                .isEqualTo("TokenHub request failed (HTTP 502).")
                .doesNotContain("secret-response-body");
    }

    @Test
    void includesRetryAfterSecondsAndParsesNumericCode() {
        TextProviderException exception = TokenHubErrorMapper.fromHttpResponse(
                429,
                "{\"error\":{\"message\":\"Too many requests\",\"code\":429001,\"request_id\":\"req-rate-1\"}}",
                "12");

        assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage())
                .contains("HTTP 429")
                .contains("code 429001")
                .contains("request_id req-rate-1")
                .contains("Too many requests")
                .contains("Retry-After: 12s");
    }

    @Test
    void truncatesEnglishMessageAndDoesNotIncludeRawBodyOrIgnoredFields() {
        String longMessage = "x".repeat(600);
        String body = "{\"error\":{\"message\":\"" + longMessage
                + "\",\"code\":\"400001\",\"request_id\":\"req-trunc-1\","
                + "\"ignored\":\"raw-secret-body\"}}";

        TextProviderException exception = TokenHubErrorMapper.fromHttpResponse(400, body, null);
        String message = exception.getMessage();
        String detail = message.substring(message.indexOf(": ") + 2);

        assertThat(exception.code()).isEqualTo("TOKENHUB_INVALID_REQUEST");
        assertThat(message).doesNotContain("raw-secret-body").doesNotContain(longMessage);
        assertThat(detail.codePointCount(0, detail.length()))
                .isEqualTo(TokenHubErrorMapper.MAX_ERROR_MESSAGE_LENGTH);
        assertThat(detail).endsWith("...");
    }

    @Test
    void mapsStreamErrorByCodePrefixWithoutHttpStatus() throws Exception {
        JsonNode error = OBJECT_MAPPER.readTree(
                        "{\"error\":{\"message\":\"Too many requests\",\"code\":\"429001\",\"request_id\":\"req-stream-1\"}}")
                .get("error");

        TextProviderException exception = TokenHubErrorMapper.fromStreamError(error);

        assertThat(exception.code()).isEqualTo("TOKENHUB_RATE_LIMITED");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage())
                .contains("code 429001")
                .contains("request_id req-stream-1")
                .contains("Too many requests")
                .doesNotContain("HTTP");
    }

    @Test
    void mapsStreamErrorWithoutStatusOrCodeToNonRetryableFallback() throws Exception {
        JsonNode error = OBJECT_MAPPER.readTree("{\"error\":{\"message\":\"Unknown failure\"}}").get("error");

        TextProviderException exception = TokenHubErrorMapper.fromStreamError(error);

        assertThat(exception.code()).isEqualTo("TOKENHUB_REQUEST_FAILED");
        assertThat(exception.retryable()).isFalse();
        assertThat(exception.getMessage())
                .isEqualTo("TokenHub request failed: Unknown failure.");
    }

    @Test
    void mapsAnthropicErrorTypeWhenNoNumericCodeExists() throws Exception {
        JsonNode error = OBJECT_MAPPER.readTree(
                "{\"type\":\"overloaded_error\",\"message\":\"Overloaded\"}");

        TextProviderException exception = TokenHubErrorMapper.fromStreamError(error);

        assertThat(exception.code()).isEqualTo("TOKENHUB_UPSTREAM_UNAVAILABLE");
        assertThat(exception.retryable()).isTrue();
        assertThat(exception.getMessage()).contains("Overloaded");
    }

    @Test
    void readsAnthropicReqidWhenRequestIdIsAbsent() {
        TextProviderException exception = TokenHubErrorMapper.fromHttpResponse(
                401,
                "{\"type\":\"error\",\"error\":{\"type\":\"authentication_error\","
                        + "\"message\":\"Invalid key\",\"reqid\":\"req-anthropic-1\"}}",
                null);

        assertThat(exception.code()).isEqualTo("TOKENHUB_AUTH_FAILED");
        assertThat(exception.getMessage())
                .contains("HTTP 401")
                .contains("req-anthropic-1")
                .contains("Invalid key");
    }

    private static String errorBody(String code, String message) {
        return "{\"error\":{\"message\":\"" + message + "\",\"code\":\"" + code
                + "\",\"request_id\":\"req-test\"}}";
    }
}
