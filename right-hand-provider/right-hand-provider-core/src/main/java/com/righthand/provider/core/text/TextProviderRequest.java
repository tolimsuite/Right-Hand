package com.righthand.provider.core.text;

import java.util.List;

public record TextProviderRequest(
        String providerCode,
        String baseUrl,
        String apiKey,
        String modelCode,
        List<TextProviderMessage> messages,
        TextProviderOptions options) {
    public TextProviderRequest {
        messages = List.copyOf(messages);
        options = options == null ? TextProviderOptions.EMPTY : options;
    }

    public TextProviderRequest(
            String providerCode,
            String baseUrl,
            String apiKey,
            String modelCode,
            List<TextProviderMessage> messages) {
        this(providerCode, baseUrl, apiKey, modelCode, messages, TextProviderOptions.EMPTY);
    }
}
