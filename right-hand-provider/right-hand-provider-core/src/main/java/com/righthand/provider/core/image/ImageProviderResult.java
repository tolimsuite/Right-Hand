package com.righthand.provider.core.image;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ImageProviderResult(String imageUrl, Map<String, Object> metadata) {
    public ImageProviderResult {
        if (imageUrl == null || imageUrl.isBlank()) {
            throw new IllegalArgumentException("Image provider result URL is required.");
        }
        metadata = metadata == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public ImageProviderResult(String imageUrl) {
        this(imageUrl, Map.of());
    }
}
