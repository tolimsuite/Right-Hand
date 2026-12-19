package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.model.ModelInvocationModes;
import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import org.junit.jupiter.api.Test;

class HeartGatewayConnectionServiceTest {
    @Test
    void rewritesOnlyTransportAndKeepsProviderProtocol() {
        HeartGatewayConnectionService service = new HeartGatewayConnectionService(enabledProperties());
        AiModelConfigVo config = originalConfig();

        service.apply(config, "volcengine:doubao-seed-1-6");

        assertEquals("http://heart.internal:8000/api/v1/upstream/volcengine%3Adoubao-seed-1-6", config.getBaseUrl());
        assertEquals("heart-service-token", config.getApiKey());
        assertNull(config.getApiSecret());
        assertEquals("Authorization", config.getAuthHeader());
        assertEquals("Bearer ", config.getAuthPrefix());
        assertEquals(ModelInvocationModes.HEART, config.getInvocationMode());
        assertEquals("volcengine:doubao-seed-1-6", config.getHeartRouteKey());
        assertEquals("openai-chat", config.getProtocol());
        assertEquals("/chat/completions", config.getApiSuffix());
        assertEquals(
                "http://heart.internal:8000/api/v1/upstream/volcengine%3Adoubao-seed-1-6/chat/completions",
                ProviderEndpointUtils.buildSubmitUrl(config.getBaseUrl(), config.getApiSuffix()));
        assertNull(config.getDedicatedConnectionRevision());
        assertNull(config.getCredentialVersion());
        assertNull(config.getOfficialRelayCredentialId());
        assertNull(config.getOfficialRelayProviderId());
        assertNull(config.getOfficialRelayUpstream());
        assertNull(config.getExtraHeadersJson());
        assertNull(config.getExtraQueryJson());
    }

    @Test
    void rejectsDisabledGatewayMissingTokenAndBlankRoute() {
        HeartGatewayProperties disabled = enabledProperties();
        disabled.setEnabled(false);
        assertThrows(
                ServiceException.class,
                () -> new HeartGatewayConnectionService(disabled)
                        .apply(originalConfig(), "volcengine:doubao-seed-1-6"));

        HeartGatewayProperties noToken = enabledProperties();
        noToken.setServiceToken("");
        assertThrows(
                ServiceException.class,
                () -> new HeartGatewayConnectionService(noToken).apply(originalConfig(), "volcengine:doubao-seed-1-6"));

        assertThrows(
                ServiceException.class,
                () -> new HeartGatewayConnectionService(enabledProperties()).apply(originalConfig(), " "));
    }

    @Test
    void buildsRelayBaseFromConfiguredBaseUrlWithoutTrailingSlash() {
        HeartGatewayProperties properties = enabledProperties();
        properties.setBaseUrl("http://heart.internal:8000/root/");
        properties.setEnabled(true);

        assertEquals(
                "http://heart.internal:8000/root/api/v1/upstream/right-hand.image.gpt-image",
                properties.relayBaseUrl("right-hand.image.gpt-image"));
    }

    private static HeartGatewayProperties enabledProperties() {
        HeartGatewayProperties properties = new HeartGatewayProperties();
        properties.setEnabled(true);
        properties.setBaseUrl("http://heart.internal:8000/");
        properties.setServiceToken("heart-service-token");
        return properties;
    }

    private static AiModelConfigVo originalConfig() {
        AiModelConfigVo config = new AiModelConfigVo();
        config.setBaseUrl("https://upstream.example/v1");
        config.setApiKey("upstream-secret");
        config.setApiSecret("upstream-signing-secret");
        config.setAuthHeader("x-upstream-key");
        config.setAuthPrefix("");
        config.setProtocol("openai-chat");
        config.setApiSuffix("/chat/completions");
        config.setCredentialVersion(3);
        config.setDedicatedConnectionRevision(5L);
        config.setOfficialRelayCredentialId(7L);
        config.setOfficialRelayProviderId(8L);
        config.setOfficialRelayUpstream("https://official.example");
        config.setExtraHeadersJson("{\"Authorization\":\"Bearer upstream-secret\"}");
        config.setExtraQueryJson("{\"key\":\"upstream-secret\"}");
        return config;
    }
}
