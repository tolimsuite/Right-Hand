package com.righthand.provider.core.speech;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record SpeechTranscriptionRequest(
        String providerCode,
        String baseUrl,
        String apiKey,
        String modelCode,
        String inputUrl,
        String audioBase64,
        String language,
        Map<String, Object> parameters) {
    public SpeechTranscriptionRequest {
        parameters = parameters == null
                ? Map.of()
                : Collections.unmodifiableMap(new LinkedHashMap<>(parameters));
    }

    public SpeechTranscriptionRequest(
            String providerCode, String baseUrl, String apiKey, String modelCode, String inputUrl) {
        this(providerCode, baseUrl, apiKey, modelCode, inputUrl, null, null, Map.of());
    }

    public SpeechTranscriptionRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            String inputUrl,
            String audioBase64,
            String language) {
        this(providerCode, baseUrl, apiKey, modelCode, inputUrl, audioBase64, language, Map.of());
    }
}
