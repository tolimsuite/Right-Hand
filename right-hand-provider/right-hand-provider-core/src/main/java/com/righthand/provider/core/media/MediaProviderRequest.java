package com.righthand.provider.core.media;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;

public record MediaProviderRequest(
        String providerCode,
        String baseUrl,
        String apiKey,
        String modelCode,
        String capability,
        String prompt,
        String size,
        List<String> referenceImages,
        List<String> referenceVideos,
        List<String> referenceAudios,
        Map<String, Object> parameters,
        String protocolDefinitionJson) {
    public MediaProviderRequest {
        referenceImages = referenceImages == null ? List.of() : List.copyOf(referenceImages);
        referenceVideos = referenceVideos == null ? List.of() : List.copyOf(referenceVideos);
        referenceAudios = referenceAudios == null ? List.of() : List.copyOf(referenceAudios);
        parameters = parameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    public MediaProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String capability,
            String prompt,
            String size) {
        this(providerCode, baseUrl, apiKey, modelCode, capability, prompt, size,
                List.of(), List.of(), List.of(), Map.of(), null);
    }

    public MediaProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String capability,
            String prompt,
            String size,
            List<String> referenceImages,
            List<String> referenceVideos,
            List<String> referenceAudios) {
        this(providerCode, baseUrl, apiKey, modelCode, capability, prompt, size,
                referenceImages, referenceVideos, referenceAudios, Map.of(), null);
    }

    public MediaProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String capability,
            String prompt,
            String size,
            List<String> referenceImages,
            List<String> referenceVideos,
            List<String> referenceAudios,
            Map<String, Object> parameters) {
        this(providerCode, baseUrl, apiKey, modelCode, capability, prompt, size,
                referenceImages, referenceVideos, referenceAudios, parameters, null);
    }
}
