package com.righthand.notification.service.webhook;

import com.righthand.support.error.ValidationException;
import java.net.URI;
import java.util.HashSet;
import java.util.Locale;
import java.util.Set;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.stereotype.Component;
import org.springframework.util.StringUtils;

@Component
public class NotificationWebhookUrlPolicy {
    private static final int MAX_PORT = 65535;

    private final Set<String> exactHosts;
    private final Set<String> suffixHosts;

    public NotificationWebhookUrlPolicy(
            @Value("${right-hand.notification.webhook-allowed-hosts:}") String allowedHosts) {
        Set<String> exact = new HashSet<>();
        Set<String> suffixes = new HashSet<>();
        if (StringUtils.hasText(allowedHosts)) {
            for (String entry : allowedHosts.split(",")) {
                String normalized = normalizeEntry(entry);
                if (normalized.startsWith(".")) {
                    suffixes.add(normalized.substring(1));
                } else {
                    exact.add(normalized);
                }
            }
        }
        this.exactHosts = Set.copyOf(exact);
        this.suffixHosts = Set.copyOf(suffixes);
    }

    public URI parseUrl(String url) {
        URI uri;
        try {
            uri = URI.create(url);
        } catch (IllegalArgumentException exception) {
            throw new ValidationException("INVALID_WEBHOOK_URL", "Webhook URL is invalid.");
        }
        String scheme = uri.getScheme();
        if (scheme == null
                || (!scheme.equalsIgnoreCase("http") && !scheme.equalsIgnoreCase("https"))) {
            throw new ValidationException(
                    "INVALID_WEBHOOK_URL", "Webhook URL must use the http or https scheme.");
        }
        if (!StringUtils.hasText(uri.getHost())) {
            throw new ValidationException("INVALID_WEBHOOK_URL", "Webhook URL must include a host.");
        }
        if (uri.getRawUserInfo() != null) {
            throw new ValidationException(
                    "INVALID_WEBHOOK_URL", "Webhook URL must not contain user information.");
        }
        if (uri.getRawFragment() != null) {
            throw new ValidationException(
                    "INVALID_WEBHOOK_URL", "Webhook URL must not contain a fragment.");
        }
        if (uri.getPort() > MAX_PORT) {
            throw new ValidationException("INVALID_WEBHOOK_URL", "Webhook URL has an invalid port.");
        }
        return uri;
    }

    public void requireAllowedHost(URI uri) {
        if (!isAllowedHost(uri.getHost())) {
            throw new ValidationException(
                    "WEBHOOK_HOST_NOT_ALLOWED", "Webhook host is not allowed: " + uri.getHost() + ".");
        }
    }

    public boolean isAllowedHost(String host) {
        if (exactHosts.isEmpty() && suffixHosts.isEmpty()) {
            return true;
        }
        String normalizedHost = normalizeHost(host);
        if (normalizedHost.isEmpty() || normalizedHost.startsWith(".")) {
            return false;
        }
        if (exactHosts.contains(normalizedHost)) {
            return true;
        }
        for (String suffix : suffixHosts) {
            if (normalizedHost.endsWith("." + suffix)) {
                return true;
            }
        }
        return false;
    }

    private static String normalizeEntry(String configuredHost) {
        String normalized = configuredHost.trim().toLowerCase(Locale.ROOT);
        boolean suffix = normalized.startsWith(".");
        while (normalized.startsWith(".")) {
            normalized = normalized.substring(1);
        }
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        if (normalized.isEmpty()) {
            throw new IllegalStateException(
                    "right-hand.notification.webhook-allowed-hosts contains an invalid host: '"
                            + configuredHost + "'.");
        }
        return suffix ? "." + normalized : normalized;
    }

    private static String normalizeHost(String host) {
        String normalized = host.toLowerCase(Locale.ROOT);
        while (normalized.endsWith(".")) {
            normalized = normalized.substring(0, normalized.length() - 1);
        }
        return normalized;
    }
}
