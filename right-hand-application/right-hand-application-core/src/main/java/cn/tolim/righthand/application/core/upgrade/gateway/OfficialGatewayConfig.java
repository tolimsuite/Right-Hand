package cn.tolim.righthand.application.core.upgrade.gateway;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import java.util.Set;
import lombok.Data;

@Data
public class OfficialGatewayConfig {

    public static final String PROVIDER_PLACEHOLDER = "{provider}";

    private boolean enabled;

    private String baseUrl;

    private String apiKey;

    private Set<Long> excludedModelIds;

    private Set<Long> excludedProviderIds;

    public boolean isModelExcluded(Long modelId) {
        if (modelId == null || CollectionUtil.isEmpty(excludedModelIds)) {
            return false;
        }
        return excludedModelIds.contains(modelId);
    }

    public boolean isProviderExcluded(Long providerId) {
        if (providerId == null || CollectionUtil.isEmpty(excludedProviderIds)) {
            return false;
        }
        return excludedProviderIds.contains(providerId);
    }

    public boolean isExcluded(Long modelId, Long providerId) {
        return isModelExcluded(modelId) || isProviderExcluded(providerId);
    }

    public String resolveBaseUrl(String providerCode) {
        if (StrUtil.isBlank(baseUrl) || !baseUrl.contains(PROVIDER_PLACEHOLDER)) {
            return baseUrl;
        }
        return baseUrl.replace(PROVIDER_PLACEHOLDER, StrUtil.nullToEmpty(providerCode));
    }
}
