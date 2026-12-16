package com.righthand.compute.service;

import com.righthand.support.error.ValidationException;
import java.net.URI;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Set;
import java.util.regex.Pattern;

final class ComputeNodeRules {
    static final int MAX_PAGE_SIZE = 100;
    static final String SCENE_ASSISTANT_TASK_KIND = "scene_assistant";
    static final Set<String> SECURITY_MODES = Set.of("LOCAL_ACCEPTANCE", "VERIFIED_ISOLATION");

    private static final Pattern TOKEN = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.-]{0,99}");
    private static final Pattern REQUEST_KEY = Pattern.compile("[A-Za-z0-9][A-Za-z0-9_.:-]{0,99}");

    private ComputeNodeRules() {
    }

    static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    static String requireToken(String value, String field) {
        if (value == null || !TOKEN.matcher(value).matches()) {
            throw new ValidationException(
                    "INVALID_COMPUTE_TOKEN",
                    field + " must start with an alphanumeric character and use at most 100 letters, digits, dots, dashes or underscores.");
        }
        return value;
    }

    static String requireRequestKey(String value, String field) {
        if (value == null || !REQUEST_KEY.matcher(value).matches()) {
            throw new ValidationException(
                    "INVALID_COMPUTE_REQUEST_KEY",
                    field + " must be 1-100 characters and use letters, digits, dots, dashes, colons or underscores.");
        }
        return value;
    }

    static List<String> normalizeTokens(List<String> values, String field) {
        if (values == null || values.isEmpty() || values.size() > 50) {
            throw new ValidationException("INVALID_COMPUTE_TOKEN", field + " must contain 1-50 capability tokens.");
        }
        LinkedHashSet<String> normalized = new LinkedHashSet<>();
        for (String value : values) {
            if (value == null) {
                throw new ValidationException("INVALID_COMPUTE_TOKEN", field + " contains an empty capability token.");
            }
            normalized.add(requireToken(value.strip(), field));
        }
        if (String.join(",", normalized).length() > 4000) {
            throw new ValidationException("INVALID_COMPUTE_TOKEN", field + " exceeds the capability list limit.");
        }
        return List.copyOf(normalized);
    }

    static String join(List<String> tokens) {
        return String.join(",", tokens);
    }

    static List<String> splitTokens(String value) {
        if (value == null || value.isBlank()) {
            return List.of();
        }
        List<String> tokens = new ArrayList<>();
        for (String token : value.split(",")) {
            if (!token.isBlank()) {
                tokens.add(token);
            }
        }
        return List.copyOf(tokens);
    }

    static String normalizeEndpoint(String endpoint) {
        URI uri = parseUri(endpoint);
        String host = uri.getHost();
        boolean loopback = "127.0.0.1".equals(host) || "[::1]".equals(host) || "::1".equals(host);
        boolean schemeAllowed = "https".equals(uri.getScheme()) || (loopback && "http".equals(uri.getScheme()));
        boolean rootPath = uri.getPath() == null || uri.getPath().isEmpty() || "/".equals(uri.getPath());
        if (host == null || uri.getUserInfo() != null || uri.getQuery() != null || uri.getFragment() != null
                || uri.getPort() == 0 || uri.getPort() > 65535 || !schemeAllowed || !rootPath) {
            throw new ValidationException(
                    "INVALID_COMPUTE_ENDPOINT",
                    "Endpoint must be an HTTPS root URL without credentials, query or fragment; loopback HTTP is allowed.");
        }
        String normalized = uri.toString();
        return normalized.endsWith("/") ? normalized.substring(0, normalized.length() - 1) : normalized;
    }

    private static URI parseUri(String endpoint) {
        if (endpoint == null || endpoint.isBlank() || endpoint.length() > 500) {
            throw new ValidationException("INVALID_COMPUTE_ENDPOINT", "Endpoint must be an HTTPS root URL.");
        }
        try {
            return URI.create(endpoint.strip());
        } catch (IllegalArgumentException invalid) {
            throw new ValidationException("INVALID_COMPUTE_ENDPOINT", "Endpoint must be a valid URL.");
        }
    }

    static String requireSecurityMode(String value) {
        if (value == null || !SECURITY_MODES.contains(value)) {
            throw new ValidationException(
                    "INVALID_COMPUTE_SECURITY_MODE",
                    "securityMode must be LOCAL_ACCEPTANCE or VERIFIED_ISOLATION.");
        }
        return value;
    }

    static String normalizeDescription(String value) {
        if (value == null) {
            return null;
        }
        String stripped = value.strip();
        return stripped.isEmpty() ? null : stripped;
    }

    static String normalizePoolFilter(String value) {
        if (value == null || value.isBlank()) {
            return null;
        }
        return value.strip();
    }

    static String upper(String value) {
        return value.strip().toUpperCase(Locale.ROOT);
    }
}
