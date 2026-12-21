package cn.tolim.righthand.application.core.model.probe.impl;

import cn.hutool.core.util.StrUtil;
import cn.hutool.http.HttpRequest;
import cn.hutool.http.HttpResponse;
import cn.tolim.righthand.application.core.model.probe.ProbeResult;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.communal.constant.HttpConstants;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;

public final class ProbeHttpSupport {

    public static final int CONNECT_TIMEOUT_MS = 3000;
    public static final int READ_TIMEOUT_MS = 8000;

    private static final int DETAIL_BODY_MAX_LEN = 500;
    private static final int HTTP_OK_MIN = 200;
    private static final int HTTP_OK_MAX_EXCLUSIVE = 300;
    private static final int HTTP_REDIRECT_MAX_EXCLUSIVE = 400;
    private static final int HTTP_UNAUTHORIZED = 401;
    private static final int HTTP_FORBIDDEN = 403;
    private static final int HTTP_NOT_FOUND = 404;
    private static final int HTTP_METHOD_NOT_ALLOWED = 405;
    private static final int HTTP_TOO_MANY_REQUESTS = 429;
    private static final int HTTP_SERVER_ERROR_MIN = 500;

    private ProbeHttpSupport() {}

    public static ProbeResult validateProvider(RightHandAiProvider provider) {
        if (Objects.isNull(provider) || StrUtil.isBlank(provider.getBaseUrl())) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.1"),
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.2"));
        }
        if (StrUtil.isBlank(provider.getApiKey())) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.3"),
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.4"));
        }
        return null;
    }

    public static String buildUrl(String baseUrl, String relativePath) {
        return ProviderEndpointUtils.buildSubmitUrl(baseUrl, relativePath);
    }

    public static String addQuery(String url, String name, String value) {
        String separator = url.contains("?") ? "&" : "?";
        return url + separator + encode(name) + "=" + encode(value);
    }

    public static String deriveSiblingPath(String apiSuffix, String siblingPath, String... knownEndings) {
        if (StrUtil.isBlank(apiSuffix)) {
            return null;
        }
        String normalized = ProviderEndpointUtils.normalizeSubmitPath(apiSuffix);
        String path = normalized.split("\\?", 2)[0];
        for (String ending : knownEndings) {
            if (StrUtil.isNotBlank(ending) && path.endsWith(ending)) {
                return path.substring(0, path.length() - ending.length()) + siblingPath;
            }
        }
        return null;
    }

    public static String encodePathSegment(String value) {
        return encode(StrUtil.trimToEmpty(value));
    }

    public static void applyAuth(
            HttpRequest request, RightHandAiProvider provider, String defaultHeader, String defaultPrefix) {
        String authHeader = StrUtil.isNotBlank(provider.getAuthHeader()) ? provider.getAuthHeader() : defaultHeader;
        String authPrefix = Objects.nonNull(provider.getAuthPrefix()) ? provider.getAuthPrefix() : defaultPrefix;
        request.header(authHeader, StrUtil.nullToEmpty(authPrefix) + provider.getApiKey(), true);
    }

    public static void applyBearerAuth(HttpRequest request, RightHandAiProvider provider) {
        applyAuth(request, provider, HttpConstants.HEADER_AUTHORIZATION, HttpConstants.AUTH_BEARER_PREFIX);
    }

    public static ProbeHttpResponse execute(HttpRequest request) {
        try (HttpResponse response = request.setConnectionTimeout(CONNECT_TIMEOUT_MS)
                .setReadTimeout(READ_TIMEOUT_MS)
                .execute()) {
            return new ProbeHttpResponse(response.getStatus(), response.body(), response.header("Content-Type"));
        }
    }

    public static ProbeResult classifyCommonFailure(ProbeHttpResponse response) {
        int status = response.status();
        String detail = detail(response);
        if (status == HTTP_UNAUTHORIZED || status == HTTP_FORBIDDEN || isStructuredAuthError(response.body())) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.5"), detail);
        }
        if (status == HTTP_TOO_MANY_REQUESTS) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.6"), detail);
        }
        if (status >= HTTP_SERVER_ERROR_MIN) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.7"), detail);
        }
        return null;
    }

    public static boolean isReadOnlyRouteUnavailable(ProbeHttpResponse response) {
        if (response.status() == HTTP_METHOD_NOT_ALLOWED) {
            return true;
        }
        if (response.status() != HTTP_NOT_FOUND) {
            return false;
        }
        String body = StrUtil.trim(response.body());
        JSONObject root = parseObject(body);
        if (Objects.isNull(root)) {
            return !isPlainModelMissing(body);
        }
        String routeMessage = firstNotBlank(root.getString("message"), root.getString("detail"));
        Object errorValue = root.get("error");
        if (errorValue instanceof JSONObject error) {
            routeMessage = firstNotBlank(error.getString("message"), error.getString("detail"), routeMessage);
        } else if (errorValue instanceof String errorText) {
            routeMessage = firstNotBlank(errorText, routeMessage);
        }
        return isRouteMissingMessage(routeMessage);
    }

    public static ProbeResult gatewayOnlyForUnavailableReadOnlyRoute() {
        ProbeResult result = ProbeResult.ok(
                Messages.get("message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
        result.setDetail(Messages.get("error.application_core.model.probe.impl.probe_http_support.8"));
        return result;
    }

    public static boolean isHttpSuccess(ProbeHttpResponse response) {
        return response.status() >= HTTP_OK_MIN && response.status() < HTTP_OK_MAX_EXCLUSIVE;
    }

    public static boolean isHttpRedirect(ProbeHttpResponse response) {
        return response.status() >= HTTP_OK_MAX_EXCLUSIVE && response.status() < HTTP_REDIRECT_MAX_EXCLUSIVE;
    }

    public static ProbeResult gatewayOnlyForRedirect(ProbeHttpResponse response) {
        ProbeResult result = ProbeResult.ok(
                Messages.get("message.application_core.model.probe.impl.abstract_gateway_reachability_probe.1"));
        result.setDetail(
                Messages.get("error.application_core.model.probe.impl.probe_http_support.9", response.status()));
        return result;
    }

    public static ProbeResult unexpected(ProbeHttpResponse response) {
        if (response.status() == HTTP_NOT_FOUND) {
            return ProbeResult.fail(
                    Messages.get("error.application_core.model.probe.impl.probe_http_support.10"), detail(response));
        }
        return ProbeResult.fail(
                Messages.get("error.application_core.model.probe.impl.probe_http_support.11"), detail(response));
    }

    public static JSONObject parseObject(String body) {
        if (StrUtil.isBlank(body)) {
            return null;
        }
        try {
            Object parsed = JSON.parse(body);
            return parsed instanceof JSONObject object ? object : null;
        } catch (Exception ignored) {
            return null;
        }
    }

    public static String resolveModelCode(RightHandAiModel model) {
        if (Objects.isNull(model)) {
            return null;
        }
        return StrUtil.isNotBlank(model.getRealModelCode()) ? model.getRealModelCode() : model.getModelCode();
    }

    public static String randomProbeId() {
        return "right-hand-probe-" + java.util.UUID.randomUUID();
    }

    public static String randomNumericTaskId() {
        long value =
                java.util.concurrent.ThreadLocalRandom.current().nextLong(1_000_000_000_000_000_000L, Long.MAX_VALUE);
        return Long.toString(value);
    }

    public static String detail(ProbeHttpResponse response) {
        return "HTTP " + response.status() + " | " + truncate(response.body());
    }

    private static boolean isRouteMissingMessage(String value) {
        if (StrUtil.isBlank(value)) {
            return false;
        }
        String normalized = value.trim().toLowerCase(Locale.ROOT);
        return normalized.contains("route not found")
                || normalized.contains("no route")
                || normalized.contains("cannot get ")
                || normalized.contains("page not found");
    }

    private static boolean isPlainModelMissing(String value) {
        if (StrUtil.isBlank(value)) {
            return false;
        }
        String normalized = value.toLowerCase(Locale.ROOT);
        return normalized.contains("model")
                && (normalized.contains("not found")
                        || normalized.contains("does not exist")
                        || normalized.contains("not exist"));
    }

    private static boolean isStructuredAuthError(String body) {
        JSONObject root = parseObject(body);
        if (Objects.isNull(root)) {
            return false;
        }
        String code = firstNotBlank(root.getString("code"), root.getString("type"));
        Object errorValue = root.get("error");
        if (errorValue instanceof JSONObject error) {
            code = firstNotBlank(error.getString("code"), error.getString("type"), code);
        } else if (errorValue instanceof String errorText) {
            code = firstNotBlank(errorText, code);
        }
        if (StrUtil.isBlank(code)) {
            return false;
        }
        String normalized = code.trim().toLowerCase(Locale.ROOT).replace('-', '_');
        return Objects.equals(normalized, "unauthorized")
                || Objects.equals(normalized, "forbidden")
                || Objects.equals(normalized, "invalid_api_key")
                || Objects.equals(normalized, "authentication_error")
                || Objects.equals(normalized, "invalidaccesskey")
                || Objects.equals(normalized, "signaturedoesnotmatch")
                || Objects.equals(normalized, "accessdenied");
    }

    private static String firstNotBlank(String... values) {
        for (String value : values) {
            if (StrUtil.isNotBlank(value)) {
                return value;
            }
        }
        return null;
    }

    private static String encode(String value) {
        return URLEncoder.encode(StrUtil.nullToEmpty(value), StandardCharsets.UTF_8);
    }

    private static String truncate(String body) {
        if (StrUtil.isBlank(body)) {
            return "";
        }
        return body.length() > DETAIL_BODY_MAX_LEN ? body.substring(0, DETAIL_BODY_MAX_LEN) : body;
    }
}
