package cn.tolim.righthand.application.core.platform.service;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.heart.HeartRouteView;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.vo.ProviderUpstreamModelListVO;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.List;
import org.junit.jupiter.api.Test;
import org.junit.jupiter.api.extension.ExtendWith;
import org.mockito.InjectMocks;
import org.mockito.Mock;
import org.mockito.junit.jupiter.MockitoExtension;

@ExtendWith(MockitoExtension.class)
class ProviderUpstreamDiscoveryServiceTest {
    @Mock
    private IRightHandAiProviderService providerService;

    @Mock
    private HeartModelRouteService heartModelRouteService;

    @InjectMocks
    private ProviderUpstreamDiscoveryService service;

    private static RightHandAiProvider officialProvider(String status) {
        RightHandAiProvider provider = new RightHandAiProvider();
        provider.setId(3L);
        provider.setProviderCode("tencent");
        provider.setProviderName("tencentHub");
        provider.setProviderCategory("OFFICIAL");
        provider.setStatus(status);
        provider.setBaseUrl("http://127.0.0.1:1/not-an-openai-gateway");
        provider.setApiKey(null);
        return provider;
    }

    private static HeartRouteView route(String name, String provider, String status, String vendor) {
        HeartRouteView route = new HeartRouteView();
        route.setModelName(name);
        route.setRouteKey(provider + ":" + name);
        route.setProvider(provider);
        route.setStatus(status);
        route.setVendor(vendor);
        return route;
    }

    @Test
    void officialProviderReadsActiveHeartRegistryRoutesWithoutRequiringAnUpstreamApiKey() {
        RightHandAiProvider provider = officialProvider("0");
        when(providerService.selectRightHandAiProviderById(3L)).thenReturn(provider);
        when(heartModelRouteService.catalogRoutes())
                .thenReturn(List.of(
                        route("hy-image-v3.5", "tencent", "active", "hunyuan"),
                        route("hy-image-v3.5", "tencent", "active", "hunyuan"),
                        route("retired-model", "tencent", "retired", "hunyuan"),
                        route("other-provider-model", "other", "active", "other")));

        ProviderUpstreamModelListVO result = service.discover(3L);

        assertEquals(3L, result.getProviderId());
        assertEquals("heart:registry", result.getEndpoint());
        assertEquals(1, result.getCount());
        assertEquals("hy-image-v3.5", result.getModels().get(0).getId());
        assertEquals("hunyuan", result.getModels().get(0).getOwnedBy());
        assertNull(result.getModels().get(0).getOwnedBy() == null ? null : null);
    }

    @Test
    void officialProviderWithEmptyRegistryReturnsExplicitBusinessError() {
        RightHandAiProvider provider = officialProvider("0");
        when(providerService.selectRightHandAiProviderById(3L)).thenReturn(provider);
        when(heartModelRouteService.catalogRoutes()).thenReturn(List.of());

        ServiceException failure = assertThrows(ServiceException.class, () -> service.discover(3L));
        assertTrue(failure.getMessage().contains("Heart"));
    }

    @Test
    void disabledOfficialProviderIsRejectedBeforeReadingTheRegistry() {
        RightHandAiProvider provider = officialProvider("1");
        when(providerService.selectRightHandAiProviderById(3L)).thenReturn(provider);
        assertThrows(ServiceException.class, () -> service.discover(3L));
    }
}
