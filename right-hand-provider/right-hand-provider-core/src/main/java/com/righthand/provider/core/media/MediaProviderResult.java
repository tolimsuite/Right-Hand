package com.righthand.provider.core.media;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record MediaProviderResult(String url, String text, Map<String, Object> metadata) {
    public MediaProviderResult {
        if (url == null || url.isBlank()) {
            throw new IllegalArgumentException("Media provider result URL is required.");
        }
        metadata = metadata == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }
}
