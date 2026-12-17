package com.righthand.sandbox.configuration;

import java.net.URI;
import java.util.Locale;
import org.springframework.util.StringUtils;

public record SandboxSettings(
        boolean enabled,
        boolean cleanupEnabled,
        long cleanupDelayMs,
        int cleanupBatchSize,
        int maxCodeLength,
        int maxCommandLength,
        int maxOutputChars,
        int maxFileBytes,
        String domain,
        String apiKeyEnv,
        SandboxAuthMode authMode,
        String region,
        String secretIdEnv,
        String secretKeyEnv,
        String sessionTokenEnv,
        String sdkEndpoint,
        String defaultTemplate,
        int defaultTimeoutSeconds,
        int maxTimeoutSeconds,
        long requestTimeoutMs,
        long executionTimeoutMs,
        int commandTimeoutSeconds,
        String apiBaseUrl,
        String envdUrlTemplate) {
    private static final int MAX_TEMPLATE_LENGTH = 200;

    public static SandboxSettings from(SandboxProperties properties) {
        SandboxProperties.Tencent tencent = properties.getTencent();
        if (tencent == null) {
            throw new IllegalStateException("right-hand.sandbox.tencent must not be null.");
        }
        String domain = requireText(tencent.getDomain(), "right-hand.sandbox.tencent.domain");
        if (domain.contains("/") || domain.chars().anyMatch(Character::isWhitespace)) {
            throw new IllegalStateException("right-hand.sandbox.tencent.domain must be a bare host name.");
        }
        try {
            if (URI.create("https://" + domain).getHost() == null) {
                throw new IllegalStateException("right-hand.sandbox.tencent.domain must be a bare host name.");
            }
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException("right-hand.sandbox.tencent.domain must be a bare host name.", exception);
        }
        String apiKeyEnv = requireText(tencent.getApiKeyEnv(), "right-hand.sandbox.tencent.api-key-env");
        SandboxAuthMode authMode = parseAuthMode(
                requireText(tencent.getAuthMode(), "right-hand.sandbox.tencent.auth-mode"));
        String region = requireText(tencent.getRegion(), "right-hand.sandbox.tencent.region");
        String secretIdEnv = requireText(
                tencent.getSecretIdEnv(), "right-hand.sandbox.tencent.secret-id-env");
        String secretKeyEnv = requireText(
                tencent.getSecretKeyEnv(), "right-hand.sandbox.tencent.secret-key-env");
        String sessionTokenEnv = requireText(
                tencent.getSessionTokenEnv(), "right-hand.sandbox.tencent.session-token-env");
        String sdkEndpoint = normalizeSdkEndpoint(tencent.getSdkEndpoint());
        String defaultTemplate = requireText(
                tencent.getDefaultTemplate(), "right-hand.sandbox.tencent.default-template");
        if (defaultTemplate.length() > MAX_TEMPLATE_LENGTH) {
            throw new IllegalStateException("right-hand.sandbox.tencent.default-template must not exceed 200 characters.");
        }
        requirePositive(properties.getCleanupDelayMs(), "right-hand.sandbox.cleanup-delay-ms");
        requirePositive(properties.getCleanupBatchSize(), "right-hand.sandbox.cleanup-batch-size");
        requirePositive(properties.getMaxCodeLength(), "right-hand.sandbox.max-code-length");
        requirePositive(properties.getMaxCommandLength(), "right-hand.sandbox.max-command-length");
        requirePositive(properties.getMaxOutputChars(), "right-hand.sandbox.max-output-chars");
        requirePositive(properties.getMaxFileBytes(), "right-hand.sandbox.max-file-bytes");
        requirePositive(tencent.getDefaultTimeoutSeconds(), "right-hand.sandbox.tencent.default-timeout-seconds");
        requirePositive(tencent.getMaxTimeoutSeconds(), "right-hand.sandbox.tencent.max-timeout-seconds");
        requirePositive(tencent.getRequestTimeoutMs(), "right-hand.sandbox.tencent.request-timeout-ms");
        requirePositive(tencent.getExecutionTimeoutMs(), "right-hand.sandbox.tencent.execution-timeout-ms");
        requirePositive(tencent.getCommandTimeoutSeconds(), "right-hand.sandbox.tencent.command-timeout-seconds");
        if (tencent.getDefaultTimeoutSeconds() > tencent.getMaxTimeoutSeconds()) {
            throw new IllegalStateException(
                    "right-hand.sandbox.tencent.default-timeout-seconds must not exceed the configured maximum timeout.");
        }
        String apiBaseUrl = StringUtils.hasText(tencent.getApiBaseUrl())
                ? tencent.getApiBaseUrl().strip()
                : "https://api." + domain;
        requireHttpUrl(apiBaseUrl, "right-hand.sandbox.tencent.api-base-url");
        String envdUrlTemplate = StringUtils.hasText(tencent.getEnvdUrlTemplate())
                ? tencent.getEnvdUrlTemplate().strip()
                : "https://{port}-{sandboxId}.{domain}";
        validateEnvdUrlTemplate(envdUrlTemplate, domain);
        return new SandboxSettings(
                properties.isEnabled(),
                properties.isCleanupEnabled(),
                properties.getCleanupDelayMs(),
                properties.getCleanupBatchSize(),
                properties.getMaxCodeLength(),
                properties.getMaxCommandLength(),
                properties.getMaxOutputChars(),
                properties.getMaxFileBytes(),
                domain,
                apiKeyEnv,
                authMode,
                region,
                secretIdEnv,
                secretKeyEnv,
                sessionTokenEnv,
                sdkEndpoint,
                defaultTemplate,
                tencent.getDefaultTimeoutSeconds(),
                tencent.getMaxTimeoutSeconds(),
                tencent.getRequestTimeoutMs(),
                tencent.getExecutionTimeoutMs(),
                tencent.getCommandTimeoutSeconds(),
                stripTrailingSlash(apiBaseUrl),
                stripTrailingSlash(envdUrlTemplate));
    }

    public String envdUrl(String sandboxId, String sandboxDomain, int port) {
        String effectiveDomain = StringUtils.hasText(sandboxDomain) ? sandboxDomain.strip() : domain;
        return envdUrlTemplate
                .replace("{sandboxId}", sandboxId)
                .replace("{port}", Integer.toString(port))
                .replace("{domain}", effectiveDomain);
    }

    public int effectiveCommandTimeoutSeconds() {
        long safeCap = Math.max(1, (executionTimeoutMs - 1000) / 1000);
        return (int) Math.min(commandTimeoutSeconds, safeCap);
    }

    public int commandResponseCharLimit() {
        long limit = (long) maxOutputChars * 8 + 4096;
        return limit > Integer.MAX_VALUE ? Integer.MAX_VALUE : (int) limit;
    }

    private static SandboxAuthMode parseAuthMode(String value) {
        try {
            return SandboxAuthMode.valueOf(value.replace('-', '_').toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "right-hand.sandbox.tencent.auth-mode must be SDK or API_KEY.", exception);
        }
    }

    private static String normalizeSdkEndpoint(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        URI uri;
        try {
            uri = URI.create(value.strip());
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(
                    "right-hand.sandbox.tencent.sdk-endpoint must be an absolute http(s) base URL.", exception);
        }
        String scheme = uri.getScheme();
        boolean hasPath = StringUtils.hasText(uri.getRawPath()) && !"/".equals(uri.getRawPath());
        if (scheme == null
                || uri.getHost() == null
                || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))
                || hasPath
                || StringUtils.hasText(uri.getRawQuery())
                || StringUtils.hasText(uri.getRawFragment())
                || uri.getRawUserInfo() != null) {
            throw new IllegalStateException(
                    "right-hand.sandbox.tencent.sdk-endpoint must be an absolute http(s) base URL without a path.");
        }
        return scheme.toLowerCase(Locale.ROOT) + "://" + uri.getRawAuthority();
    }

    private static void validateEnvdUrlTemplate(String template, String domain) {
        if (!template.contains("{sandboxId}") || !template.contains("{port}")) {
            throw new IllegalStateException(
                    "right-hand.sandbox.tencent.envd-url-template must contain {sandboxId} and {port}.");
        }
        String sample = template
                .replace("{sandboxId}", "sandbox")
                .replace("{port}", "49999")
                .replace("{domain}", domain);
        requireHttpUrl(sample, "right-hand.sandbox.tencent.envd-url-template");
    }

    private static void requireHttpUrl(String value, String property) {
        URI uri;
        try {
            uri = URI.create(value);
        } catch (IllegalArgumentException exception) {
            throw new IllegalStateException(property + " must be an absolute http(s) URL.", exception);
        }
        String scheme = uri.getScheme();
        if (scheme == null || uri.getHost() == null
                || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new IllegalStateException(property + " must be an absolute http(s) URL.");
        }
    }

    private static String requireText(String value, String property) {
        if (!StringUtils.hasText(value)) {
            throw new IllegalStateException(property + " must not be blank.");
        }
        return value.strip();
    }

    private static void requirePositive(long value, String property) {
        if (value <= 0) {
            throw new IllegalStateException(property + " must be positive.");
        }
    }

    private static String stripTrailingSlash(String value) {
        String normalized = value;
        while (normalized.endsWith("/")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
