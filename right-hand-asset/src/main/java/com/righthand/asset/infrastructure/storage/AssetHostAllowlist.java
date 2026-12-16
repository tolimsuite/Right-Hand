package com.righthand.asset.infrastructure.storage;

import java.util.HashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;

final class AssetHostAllowlist {
    private static final String DEFAULT_PROPERTY = "right-hand.asset.allowed-hosts";
    private final Set<String> exactHosts;
    private final Set<String> suffixHosts;
    private final String propertyName;

    AssetHostAllowlist(List<String> allowedHosts) {
        this(allowedHosts, DEFAULT_PROPERTY);
    }

    AssetHostAllowlist(List<String> allowedHosts, String propertyName) {
        this.propertyName = propertyName;
        Set<String> exact = new HashSet<>();
        Set<String> suffixes = new HashSet<>();
        for (String allowedHost : allowedHosts) {
            String normalized = normalizeEntry(allowedHost);
            if (normalized.startsWith(".")) {
                suffixes.add(normalized.substring(1));
            } else {
                exact.add(normalized);
            }
        }
        this.exactHosts = Set.copyOf(exact);
        this.suffixHosts = Set.copyOf(suffixes);
    }

    boolean allows(String host) {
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

    private String normalizeEntry(String configuredHost) {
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
                    propertyName + " contains an invalid host: '" + configuredHost + "'.");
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
