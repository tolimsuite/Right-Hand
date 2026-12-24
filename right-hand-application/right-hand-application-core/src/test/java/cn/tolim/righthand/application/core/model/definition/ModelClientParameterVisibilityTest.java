package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelClientParameterVisibilityTest {
    @Test
    void keepsCanvasDubbingAudioUrlAsFileSlotButStillHidesDedicatedAsrRawInput() {
        ModelParameter dubbing = field("audioUrl", "string", null);
        dubbing.setRequired(true);
        ModelClientParameterVisibility.Result canvasAudio =
                ModelClientParameterVisibility.sanitize(List.of(dubbing), "audio", "dubbing");
        assertEquals(null, canvasAudio.parameters().get(0).getWidget());
        assertEquals(0, canvasAudio.hiddenUnsupported().size());

        ModelParameter asr = field("audioUrl", "string", null);
        asr.setRequired(true);
        ModelClientParameterVisibility.Result dedicated =
                ModelClientParameterVisibility.sanitize(List.of(asr), "audio", "speech_to_text");
        assertEquals("hidden", dedicated.parameters().get(0).getWidget());
        assertEquals(1, dedicated.hiddenUnsupported().size());
    }

    @Test
    void hidesRawUrlControlsWithoutMutatingHeartWireDefinitions() {
        ModelParameter wmUrl = field("wm_url", "string", null);
        ModelParameter imageUrl = field("image_url", "string", "image");
        ModelParameter audioUrl = field("audio_url", "string", "hidden");
        ModelParameter logoUrl = field("logo_url", "string", null);
        ModelParameter logoImage = field("logo_image", "string", "hidden");
        ModelParameter rect = field("logo_rect", "object", null);
        rect.setProperties(List.of(field("x", "integer", null)));
        ModelParameter logoParam = field("logo_param", "object", null);
        logoParam.setProperties(List.of(logoUrl, logoImage, rect));

        ModelClientParameterVisibility.Result result =
                ModelClientParameterVisibility.sanitize(List.of(wmUrl, imageUrl, audioUrl, logoParam));

        Map<String, ModelParameter> top = Map.of(
                "wm_url", result.parameters().get(0),
                "image_url", result.parameters().get(1),
                "audio_url", result.parameters().get(2));
        ModelParameter visibleLogo = result.parameters().get(3);
        Map<String, ModelParameter> logoChildren = logoProperties(visibleLogo);
        assertEquals("hidden", top.get("wm_url").getWidget());
        assertEquals("image", top.get("image_url").getWidget());
        assertEquals("hidden", top.get("audio_url").getWidget());
        assertEquals("hidden", logoChildren.get("logo_url").getWidget());
        assertEquals("hidden", logoChildren.get("logo_image").getWidget());
        assertNull(logoChildren.get("logo_rect").getWidget());
        assertEquals(2, result.hiddenUnsupported().size());
        assertEquals("wm_url", result.hiddenUnsupported().get(0).get("path"));
        assertEquals("logo_param.logo_url", result.hiddenUnsupported().get(1).get("path"));
        assertNull(wmUrl.getWidget());
        assertNull(logoUrl.getWidget());
    }

    private static Map<String, ModelParameter> logoProperties(ModelParameter logo) {
        return logo.getProperties().stream()
                .collect(java.util.stream.Collectors.toMap(ModelParameter::getName, value -> value));
    }

    private static ModelParameter field(String name, String type, String widget) {
        ModelParameter parameter = new ModelParameter();
        parameter.setName(name);
        parameter.setType(type);
        parameter.setWidget(widget);
        return parameter;
    }
}
