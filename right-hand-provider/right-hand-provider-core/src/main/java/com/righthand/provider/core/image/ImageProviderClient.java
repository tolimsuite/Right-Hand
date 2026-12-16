package com.righthand.provider.core.image;

public interface ImageProviderClient {
    String protocol();

    ImageProviderResult generate(ImageProviderRequest request);
}
