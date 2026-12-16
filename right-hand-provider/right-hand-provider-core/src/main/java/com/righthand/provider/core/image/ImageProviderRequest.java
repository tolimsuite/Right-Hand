package com.righthand.provider.core.image;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record ImageProviderRequest(
        String providerCode,
        String baseUrl,
        String apiKey,
        String modelCode,
        String prompt,
        String size,
        List<String> referenceImages,
        String operation,
        Map<String, Object> parameters,
        String protocolDefinitionJson) {
    public ImageProviderRequest {
        referenceImages = referenceImages == null ? List.of() : List.copyOf(referenceImages);
        operation = operation == null || operation.isBlank() ? "generate" : operation.strip().toLowerCase();
        parameters = parameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    public ImageProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String prompt,
            String size) {
        this(providerCode, baseUrl, apiKey, modelCode, prompt, size,
                List.of(), "generate", Map.of(), null);
    }

    public ImageProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String prompt,
            String size,
            List<String> referenceImages,
            String operation) {
        this(providerCode, baseUrl, apiKey, modelCode, prompt, size,
                referenceImages, operation, Map.of(), null);
    }

    public ImageProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String prompt,
            String size,
            List<String> referenceImages,
            String operation,
            Map<String, Object> parameters) {
        this(providerCode, baseUrl, apiKey, modelCode, prompt, size,
                referenceImages, operation, parameters, null);
    }
}
