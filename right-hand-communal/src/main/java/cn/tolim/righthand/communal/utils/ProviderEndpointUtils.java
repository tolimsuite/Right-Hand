package cn.tolim.righthand.communal.utils;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URLEncoder;
import java.nio.charset.StandardCharsets;
import java.util.Locale;
import java.util.Objects;
import java.util.regex.Matcher;
import java.util.regex.Pattern;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ProviderEndpointUtils {
    public static final int MAX_ENDPOINT_LENGTH = 500;

    private static final Pattern PERCENT_ESCAPE = Pattern.compile("%[0-9a-fA-F]{2}");
    private static final Pattern ENCODED_PATH_SEPARATOR = Pattern.compile("(?i)%2f|%5c");
    private static final Pattern ENCODED_DOT = Pattern.compile("(?i)%2e");
    private static final Pattern ENCODED_CONTROL = Pattern.compile("(?i)%0a|%0d|%09");
    private static final String MODEL_PLACEHOLDER = "{model}";

    private ProviderEndpointUtils() {}

    public static String normalizeSubmitPath(String endpoint) {
        return normalizeRelativePathWithAudit(endpoint, false);
    }

    public static String normalizeTaskQueryTemplate(String endpoint) {
        return normalizeRelativePathWithAudit(endpoint, true);
    }

    public static String buildSubmitUrl(String baseUrl, String endpoint) {
        return normalizeBaseUrl(baseUrl) + normalizeSubmitPath(endpoint);
    }

    public static String buildTaskQueryUrl(String baseUrl, String endpoint, String taskId) {
        if (StrUtil.isBlank(taskId)) {
            log.warn(Messages.get("log.communal.utils.provider_endpoint_utils.1"));
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.tokendance.provider.common.token_dance_endpoints.1"));
        }
        String template = normalizeTaskQueryTemplate(endpoint);
        String encodedTaskId =
                URLEncoder.encode(taskId.trim(), StandardCharsets.UTF_8).replace("+", "%20");
        return normalizeBaseUrl(baseUrl) + template.replace("%s", encodedTaskId);
    }

    public static String buildModelSubmitUrl(String baseUrl, String endpointTemplate, String model) {
        String template = normalizeSubmitPath(endpointTemplate);
        if (StrUtil.isBlank(model) || countOccurrences(template, MODEL_PLACEHOLDER) != 1) {
            log.warn(Messages.get("log.communal.utils.provider_endpoint_utils.2"));
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.media.provider.impl.configurable_async_image_provider_client.2"));
        }
        String encodedModel =
                URLEncoder.encode(model.trim(), StandardCharsets.UTF_8).replace("+", "%20");
        return normalizeBaseUrl(baseUrl) + template.replace(MODEL_PLACEHOLDER, encodedModel);
    }

    private static String normalizeRelativePath(String endpoint, boolean taskTemplate) {
        if (StrUtil.isBlank(endpoint)) {
            throw new IllegalArgumentException(
                    taskTemplate
                            ? Messages.get("error.communal.utils.provider_endpoint_utils.8")
                            : Messages.get("error.communal.utils.provider_endpoint_utils.9"));
        }
        String normalized = endpoint.trim();
        if (normalized.length() > MAX_ENDPOINT_LENGTH) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.1"));
        }
        if (!normalized.startsWith("/") || normalized.startsWith("//")) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.2"));
        }
        if (normalized.indexOf('\\') >= 0
                || normalized.indexOf('\r') >= 0
                || normalized.indexOf('\n') >= 0
                || normalized.indexOf('\t') >= 0) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.3"));
        }
        String lower = normalized.toLowerCase(Locale.ROOT);
        if (lower.contains("://")
                || normalized.indexOf('#') >= 0
                || ENCODED_PATH_SEPARATOR.matcher(normalized).find()
                || ENCODED_DOT.matcher(normalized).find()
                || ENCODED_CONTROL.matcher(normalized).find()) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.4"));
        }
        String rawPath = normalized.split("\\?", 2)[0];
        if (rawPath.length() > 1 && rawPath.contains("//")) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.4"));
        }
        for (String segment : rawPath.split("/", -1)) {
            if (Objects.equals(".", segment) || Objects.equals("..", segment)) {
                throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.4"));
            }
        }
        validatePercentTokens(normalized, taskTemplate);
        return normalized;
    }

    private static String normalizeRelativePathWithAudit(String endpoint, boolean taskTemplate) {
        try {
            return normalizeRelativePath(endpoint, taskTemplate);
        } catch (IllegalArgumentException exception) {
            log.warn(Messages.get(
                    "log.communal.utils.provider_endpoint_utils.3",
                    taskTemplate ? "query" : "submit",
                    endpoint == null ? 0 : endpoint.length(),
                    exception.getMessage()));
            throw exception;
        }
    }

    private static void validatePercentTokens(String endpoint, boolean taskTemplate) {
        int placeholderCount = 0;
        for (int index = 0; index < endpoint.length(); index++) {
            if (endpoint.charAt(index) != '%') {
                continue;
            }
            if (endpoint.startsWith("%s", index)) {
                placeholderCount++;
                index++;
                continue;
            }
            Matcher matcher = PERCENT_ESCAPE.matcher(endpoint);
            matcher.region(index, endpoint.length());
            if (!matcher.lookingAt()) {
                throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.5"));
            }
            index += 2;
        }
        if (taskTemplate && placeholderCount != 1) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.6"));
        }
        if (!taskTemplate && placeholderCount > 0) {
            throw new IllegalArgumentException(Messages.get("error.communal.utils.provider_endpoint_utils.7"));
        }
    }

    private static int countOccurrences(String value, String token) {
        int count = 0;
        int index = 0;
        while ((index = value.indexOf(token, index)) >= 0) {
            count++;
            index += token.length();
        }
        return count;
    }

    private static String normalizeBaseUrl(String baseUrl) {
        if (!GatewayUrlUtils.isBaseGatewayUrl(baseUrl)) {
            log.warn(Messages.get(
                    "log.communal.utils.provider_endpoint_utils.4", baseUrl == null ? 0 : baseUrl.length()));
            throw new IllegalArgumentException(Messages.get(
                    "error.application_core.tokendance.provider.audio.token_dance_web_socket_audio_support.3"));
        }
        return GatewayUrlUtils.normalizeBaseGatewayUrl(baseUrl);
    }
}
