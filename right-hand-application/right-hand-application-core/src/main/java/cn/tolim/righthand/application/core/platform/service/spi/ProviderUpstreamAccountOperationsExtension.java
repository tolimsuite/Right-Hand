package cn.tolim.righthand.application.core.platform.service.spi;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import java.util.Map;

public interface ProviderUpstreamAccountOperationsExtension {
    boolean supports(String providerCode);

    Map<String, Object> capabilities(RightHandAiProvider provider);

    default Map<String, Object> balanceCapabilities(RightHandAiProvider provider) {
        return capabilities(provider);
    }

    Map<String, Object> balance(RightHandAiProvider provider, Long startTime, Long endTime, String resourcePackName);
}
