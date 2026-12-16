package com.righthand.provider.core.threed;

public interface ThreeDProviderClient {
    String protocol();

    ThreeDProviderResult generate(ThreeDProviderRequest request);
}
