package cn.tolim.righthand.application.core.media.provider.audio;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.heart.HeartModelRouteService;
import cn.tolim.righthand.application.core.heart.HeartRouteView;
import cn.tolim.righthand.support.exception.ServiceException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import org.junit.jupiter.api.Test;

class OfficialAudioContractRegistryTest {
    @Test
    void audioTemplatesComeFromTheHeartRouteCatalog() throws Exception {
        HeartModelRouteService routes = mock(HeartModelRouteService.class);
        HeartRouteView view = new HeartRouteView();
        view.setModality("audio");
        view.setModelName("mureka-9.5");
        view.setVendor("mureka");
        view.setCapabilityDefinitions(new ObjectMapper().readTree("""
                [{
                  "code":"post_lyrics_generate",
                  "label":"生成歌词",
                  "generateMode":"lyrics",
                  "enabled":true,
                  "defaultCapability":false,
                  "bindings":[{
                    "code":"official",
                    "protocol":"mureka-audio",
                    "defaultBinding":true,
                    "enabled":true,
                    "capability":{"officialAudioOperation":"mureka.post.lyrics_generate"}
                  }]
                }]
                """));
        when(routes.catalogRoutes()).thenReturn(List.of(view));

        OfficialAudioContractRegistry registry = new OfficialAudioContractRegistry(routes);

        JsonNode template = registry.template("mureka-9.5");
        assertEquals("mureka-9.5", template.path("realModelCode").asText());
        assertEquals(
                "post_lyrics_generate",
                template.path("capabilities").get(0).path("code").asText());
        assertFalse(registry.catalog("mureka").isEmpty());
        assertTrue(registry.catalog("mureka").stream()
                .anyMatch(item -> "mureka.post.lyrics_generate".equals(item.get("code"))));
        assertThrows(ServiceException.class, () -> registry.template("unknown-audio-model"));
    }
}
