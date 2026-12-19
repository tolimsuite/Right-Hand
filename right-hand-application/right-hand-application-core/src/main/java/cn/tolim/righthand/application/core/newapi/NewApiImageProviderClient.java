package cn.tolim.righthand.application.core.newapi;

import cn.tolim.righthand.application.core.media.provider.impl.OpenAiImageProviderClient;
import org.springframework.stereotype.Component;

@Component
public class NewApiImageProviderClient extends OpenAiImageProviderClient {
    @Override
    public String protocol() {
        return "newapi-image";
    }

    @Override
    public boolean supportsProviderCode(String providerCode) {
        return false;
    }
}
