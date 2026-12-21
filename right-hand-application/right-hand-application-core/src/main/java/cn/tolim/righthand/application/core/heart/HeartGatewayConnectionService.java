package cn.tolim.righthand.application.core.heart;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.net.URI;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class HeartGatewayConnectionService {
    private static final String SERVICE_AUTH_HEADER = "Authorization";
    private static final String SERVICE_AUTH_PREFIX = "Bearer ";

    private final HeartGatewayProperties properties;

    public void apply(AiModelConfigVo config, String routeKey) {
        if (config == null)
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.1"), 400);
        if (StrUtil.isBlank(routeKey))
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.2"), 400);
        if (!properties.isEnabled())
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.3"), 500);
        if (StrUtil.isBlank(properties.getBaseUrl()))
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.4"), 500);
        if (StrUtil.isBlank(properties.getServiceToken()))
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.5"), 500);
        String relayBaseUrl = properties.relayBaseUrl(routeKey);
        validateRelayUri(relayBaseUrl);
        config.setInvocationMode(ModelInvocationModes.HEART);
        config.setHeartRouteKey(routeKey.trim());
        config.setBaseUrl(relayBaseUrl);
        config.setApiKey(properties.getServiceToken().trim());
        config.setApiSecret(null);
        config.setAuthHeader(SERVICE_AUTH_HEADER);
        config.setAuthPrefix(SERVICE_AUTH_PREFIX);
        config.setExtraHeadersJson(null);
        config.setExtraQueryJson(null);
        config.setCredentialVersion(null);
        config.setDedicatedConnectionRevision(null);
        config.setOfficialRelayCredentialId(null);
        config.setOfficialRelayProviderId(null);
        config.setOfficialRelayUpstream(null);
    }

    private void validateRelayUri(String relayBaseUrl) {
        try {
            URI uri = URI.create(relayBaseUrl);
            if (uri.getHost() == null
                    || (!"http".equalsIgnoreCase(uri.getScheme()) && !"https".equalsIgnoreCase(uri.getScheme()))) {
                throw new IllegalArgumentException("invalid relay url");
            }
        } catch (IllegalArgumentException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.heart.heart_gateway_connection_service.6"), 500);
        }
    }
}
