package com.righthand.provider.core.threed;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ThreeDProviderRequest(
        String providerCode,
        String baseUrl,
        String apiKey,
        String modelCode,
        String prompt,
        List<String> referenceImages,
        Map<String, Object> parameters) {
    public ThreeDProviderRequest {
        referenceImages = referenceImages == null ? List.of() : List.copyOf(referenceImages);
        parameters = parameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    public ThreeDProviderRequest(
            String providerCode, String baseUrl, String apiKey, String modelCode, String prompt) {
        this(providerCode, baseUrl, apiKey, modelCode, prompt, List.of(), Map.of());
    }

    public ThreeDProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String prompt,
            List<String> referenceImages) {
        this(providerCode, baseUrl, apiKey, modelCode, prompt, referenceImages, Map.of());
    }
}
