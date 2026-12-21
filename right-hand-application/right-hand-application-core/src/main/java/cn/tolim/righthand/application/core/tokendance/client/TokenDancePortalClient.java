package cn.tolim.righthand.application.core.tokendance.client;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.tokendance.config.TokenDanceAccountProperties;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.math.BigDecimal;
import java.net.URI;
import java.time.Instant;
import java.util.Date;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TokenDancePortalClient {
    public static final String BALANCE_PATH = "/portal/api/v1/user/balance";
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_RESPONSE_LENGTH = 64 * 1024;

    private final TokenDanceAccountProperties properties;

    public String exchangeApiKey(String code, String codeVerifier) {
        JsonNode root = post(
                endpoint("/portal/api/v1/auth/keys"),
                null,
                JSONUtil.toJsonStr(Map.of(
                        "code", code,
                        "code_verifier", codeVerifier,
                        "code_challenge_method", "S256")),
                "OAUTH_EXCHANGE");
        String key = root.path("key").asText("").trim();
        if (StrUtil.isBlank(key) || key.length() > 4096) {
            log.error(Messages.get("log.application_core.tokendance.client.token_dance_portal_client.1"));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.1"),
                    "INVALID_KEY_RESPONSE",
                    true);
        }
        return key;
    }

    public TokenDancePortalModels.Balance queryBalance(String apiKey) {
        JsonNode root = get(endpoint(BALANCE_PATH), apiKey, "BALANCE_QUERY");
        JsonNode balance = root.path("balance");
        if (!balance.isObject()) {
            log.error(Messages.get("log.application_core.tokendance.client.token_dance_portal_client.2"));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.2"),
                    "INVALID_BALANCE_RESPONSE",
                    false);
        }
        TokenDancePortalModels.Balance result = new TokenDancePortalModels.Balance();
        result.setCreditsMicros(requireMicroAmount(balance.get("credits"), "credits", false));
        result.setCreditsUsedMicros(requireMicroAmount(balance.get("credits_used"), "credits_used", false));
        result.setBalanceMicros(requireMicroAmount(balance.get("balance"), "balance", true));
        return result;
    }

    public String authorizationEndpoint() {
        return endpoint("/auth");
    }

    private JsonNode get(String url, String apiKey, String operation) {
        try (HttpResponse response = HttpRequest.get(url)
                .header("Authorization", "Bearer " + apiKey)
                .header("Accept", "application/json")
                .setFollowRedirects(false)
                .timeout(timeoutMillis())
                .execute()) {
            return parseResponse(response, operation);
        } catch (TokenDancePortalException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.tokendance.client.token_dance_portal_client.3",
                    operation,
                    ex.getClass().getSimpleName()));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.3"),
                    operation + "_UNAVAILABLE",
                    true);
        }
    }

    private JsonNode post(String url, String apiKey, String body, String operation) {
        try {
            HttpRequest request = HttpRequest.post(url)
                    .header("Content-Type", "application/json")
                    .header("Accept", "application/json")
                    .setFollowRedirects(false)
                    .body(body)
                    .timeout(timeoutMillis());
            if (StrUtil.isNotBlank(apiKey)) {
                request.header("Authorization", "Bearer " + apiKey);
            }
            try (HttpResponse response = request.execute()) {
                return parseResponse(response, operation);
            }
        } catch (TokenDancePortalException ex) {
            throw ex;
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.tokendance.client.token_dance_portal_client.3",
                    operation,
                    ex.getClass().getSimpleName()));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.3"),
                    operation + "_UNAVAILABLE",
                    true);
        }
    }

    private JsonNode parseResponse(HttpResponse response, String operation) {
        String raw = response.body();
        int status = response.getStatus();
        if (StrUtil.length(raw) > MAX_RESPONSE_LENGTH) {
            log.warn(Messages.get(
                    "log.application_core.tokendance.client.token_dance_portal_client.4",
                    operation,
                    status,
                    StrUtil.length(raw)));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.4"),
                    operation + "_OVERSIZED",
                    true);
        }
        JsonNode root = null;
        try {
            if (JSONUtil.isTypeJSON(raw)) {
                root = MAPPER.readTree(raw);
            }
        } catch (Exception ignored) {
            root = null;
        }
        if (status < 200 || status >= 300 || root == null || !root.isObject()) {
            log.warn(Messages.get(
                    "log.application_core.tokendance.client.token_dance_portal_client.5",
                    operation,
                    status,
                    StrUtil.length(raw)));
            String code = root == null
                    ? "HTTP_" + status
                    : StrUtil.blankToDefault(root.path("error").path("code").asText(), "HTTP_" + status);
            boolean successfulWriteWithInvalidBody = status >= 200
                    && status < 300
                    && ("OAUTH_EXCHANGE".equals(operation) || "PAYMENT_CREATE".equals(operation));
            boolean uncertain = status >= 500 || status <= 0 || successfulWriteWithInvalidBody;
            throw new TokenDancePortalException(safeMessage(status), sanitizeCode(code), uncertain);
        }
        return root;
    }

    private BigDecimal requireMicroAmount(JsonNode node, String field, boolean allowNegative) {
        if (node == null || node.isNull()) {
            log.error(Messages.get("log.application_core.tokendance.client.token_dance_portal_client.6", field));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.2"),
                    "INVALID_BALANCE_RESPONSE",
                    false);
        }
        String text = node.asText("").trim();
        if (!text.matches(allowNegative ? "-?\\d+" : "\\d+")) {
            log.error(Messages.get(
                    "log.application_core.tokendance.client.token_dance_portal_client.7", field, allowNegative));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.2"),
                    "INVALID_BALANCE_RESPONSE",
                    false);
        }
        try {
            return new BigDecimal(text);
        } catch (NumberFormatException ex) {
            log.error(Messages.get("log.application_core.tokendance.client.token_dance_portal_client.8", field));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.2"),
                    "INVALID_BALANCE_RESPONSE",
                    false);
        }
    }

    private Integer optionalInteger(JsonNode node) {
        if (node == null || node.isNull() || !node.canConvertToInt()) {
            return null;
        }
        return node.asInt();
    }

    private Date unixSeconds(JsonNode node) {
        if (node == null || node.isNull() || !node.canConvertToLong()) {
            return null;
        }
        long seconds = node.asLong();
        if (seconds <= 0 || seconds > 253402300799L) {
            return null;
        }
        return Date.from(Instant.ofEpochSecond(seconds));
    }

    private String nullableText(JsonNode node, int maxLength) {
        if (node == null || node.isNull()) {
            return null;
        }
        String value = node.asText("").trim();
        if (StrUtil.isBlank(value)) {
            return null;
        }
        if (value.length() > maxLength) {
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.4"),
                    "FIELD_TOO_LONG",
                    false);
        }
        return value;
    }

    private String endpoint(String path) {
        URI origin = portalOrigin();
        return origin.toString().replaceAll("/+$", "") + path;
    }

    private URI portalOrigin() {
        try {
            URI uri = URI.create(StrUtil.trim(properties.getPortalBaseUrl())).normalize();
            boolean loopbackHttp = "http".equalsIgnoreCase(uri.getScheme())
                    && ("127.0.0.1".equals(uri.getHost()) || "localhost".equalsIgnoreCase(uri.getHost()));
            String path = StrUtil.nullToEmpty(uri.getPath());
            if ((!"https".equalsIgnoreCase(uri.getScheme()) && !loopbackHttp)
                    || StrUtil.isBlank(uri.getHost())
                    || uri.getUserInfo() != null
                    || uri.getFragment() != null
                    || uri.getQuery() != null
                    || !(path.isEmpty() || "/".equals(path))) {
                throw new IllegalArgumentException("invalid portal base url");
            }
            return uri;
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.tokendance.client.token_dance_portal_client.9"));
            throw new TokenDancePortalException(
                    Messages.get("error.application_core.tokendance.client.token_dance_portal_client.5"),
                    "INVALID_PORTAL_URL",
                    false);
        }
    }

    private int effectivePort(URI uri) {
        if (uri.getPort() >= 0) {
            return uri.getPort();
        }
        return "https".equalsIgnoreCase(uri.getScheme()) ? 443 : 80;
    }

    private int timeoutMillis() {
        return Math.max(1_000, Math.min(properties.getHttpTimeoutMillis(), 120_000));
    }

    private String safeMessage(int status) {
        if (status == 401 || status == 403) {
            return "上游鉴权无效";
        }
        if (status == 429) {
            return "请求过于频繁";
        }
        return status >= 500 ? "上游服务不可用" : "上游请求失败";
    }

    private String sanitizeCode(String code) {
        String value = StrUtil.blankToDefault(StrUtil.trim(code), "UNKNOWN").toUpperCase();
        return value.matches("[A-Z0-9_-]{1,64}") ? value : "UNKNOWN";
    }
}
