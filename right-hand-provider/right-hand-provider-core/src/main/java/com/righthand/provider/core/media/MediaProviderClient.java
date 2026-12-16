package com.righthand.provider.core.media;

public interface MediaProviderClient {
    String protocol();

    MediaProviderResult generate(MediaProviderRequest request);
}
