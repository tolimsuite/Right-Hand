package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.dto.ProviderUpstreamTaskQuery;
import java.util.Map;

public interface IProviderUpstreamOperationsService {
    Map<String, Object> capabilities(Long providerId);

    Map<String, Object> balanceCapabilities(RightHandAiProvider provider);

    Map<String, Object> balance(Long providerId, Long startTime, Long endTime, String resourcePackName);

    Map<String, Object> tasks(Long providerId, ProviderUpstreamTaskQuery query);
}
