package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.model.definition.ModelCapabilityOverrideService;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HeartModelRouteServiceTest {
    private final ObjectMapper objectMapper = new ObjectMapper();

    @Test
    void parsesHeartCapabilityDefinitionsWithCamelCaseWireNames() throws Exception {
        HeartGatewayHttpClient client = mock(HeartGatewayHttpClient.class);
        HeartRouteView view = new HeartRouteView();
        view.setRouteKey("right-hand.image.seedream-edit");
        view.setCapabilityDefinitions(objectMapper.readTree("""
                [{
                  "code":"image_edit",
                  "label":"图片编辑",
                  "generateMode":"image_edit",
                  "enabled":true,
                  "defaultCapability":true,
                  "parameters":[{"name":"expectedImageCount","type":"integer","maximum":4}],
                  "bindings":[{
                    "code":"route-1",
                    "protocol":"seedream:image-edit",
                    "upstreamModel":"seedream-edit-v1",
                    "apiSuffix":"/v1/images/edits",
                    "defaultBinding":true,
                    "enabled":true,
                    "capability":{"supportsImageInput":"true","minReferenceImages":"1"},
                    "presentation":{"supportsImageInput":true},
                    "fixedParameters":{"model":"seedream-edit-v1"},
                    "parameterMapping":{"aspect_ratio":"aspectRatio"},
                    "mappings":[{"source":"aspectRatio","target":"aspect_ratio","type":"string"}]
                  }]
                }]
                """));
        HeartRouteCatalog catalog = new HeartRouteCatalog();
        catalog.setModels(List.of(view));
        when(client.fetchRouteCatalog()).thenReturn(catalog);

        HeartModelRouteService service =
                new HeartModelRouteService(client, objectMapper, mock(ModelCapabilityOverrideService.class));
        List<ModelCapabilityDefinition> definitions = service.definitions("right-hand.image.seedream-edit");

        assertEquals(1, definitions.size());
        ModelCapabilityDefinition definition = definitions.get(0);
        assertEquals("image_edit", definition.getCode());
        assertEquals("image_edit", definition.getGenerateMode());
        assertTrue(definition.getDefaultCapability());
        assertEquals("expectedImageCount", definition.getParameters().get(0).getName());
        ModelProtocolBinding binding = definition.getBindings().get(0);
        assertEquals("seedream:image-edit", binding.getProtocol());
        assertEquals("/v1/images/edits", binding.getApiSuffix());
        assertEquals(Boolean.TRUE, binding.getCapability().get("supportsImageInput"));
        assertEquals("aspect_ratio", binding.getMappings().get(0).getTarget());
        assertEquals("seedream-edit-v1", binding.getFixedParameters().get("model"));
        assertEquals(null, definition.getEvidenceStatus());

        Map<String, List<ModelCapabilityDefinition>> again =
                service.definitionsByRouteKey(List.of("RIGHT-HAND.IMAGE.SEEDREAM-EDIT"));
        assertEquals(1, again.size());
        verify(client, times(1)).fetchRouteCatalog();
    }
}
