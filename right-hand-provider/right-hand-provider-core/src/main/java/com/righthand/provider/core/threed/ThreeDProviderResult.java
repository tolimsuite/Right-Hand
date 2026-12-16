package com.righthand.provider.core.threed;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record ThreeDProviderResult(
        String modelUrl, String taskId, String status, Map<String, Object> metadata) {
    public ThreeDProviderResult {
        if (modelUrl == null || modelUrl.isBlank()) {
            throw new IllegalArgumentException("3D provider result model URL is required.");
        }
        metadata = metadata == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(metadata));
    }

    public ThreeDProviderResult(String modelUrl, String taskId, String status) {
        this(modelUrl, taskId, status, Map.of());
    }
}
