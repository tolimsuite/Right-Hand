package com.righthand.provider.core.text;

public interface TextProviderClient {
    String protocol();

    TextProviderResult complete(TextProviderRequest request);

    default TextProviderResult completeWithRetry(TextProviderRequest request, TextProviderRetryPolicy policy) {
        return TextProviderRetrySupport.complete(this, request, policy);
    }
}
