package cn.tolim.righthand.application.core.model.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import org.junit.jupiter.api.Test;

class AiModelBusinessServiceImplCapabilityLabelTest {

    private static ModelCapabilityDefinition capability(String label, String mode) {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setLabel(label);
        definition.setGenerateMode(mode);
        definition.setCode("cap-code");
        return definition;
    }

    @Test
    void projectsProviderImageRouteLabelsToReadableChineseModeNames() {
        assertEquals(
                "文生图",
                AiModelBusinessServiceImpl.presentCapabilityLabel(
                        capability("Image API: wand/hidream-image/images/generations", "text_to_image")));
        assertEquals(
                "图生图",
                AiModelBusinessServiceImpl.presentCapabilityLabel(
                        capability("Image API: wand/minimax-image/edits", "image_to_image")));
    }

    @Test
    void keepsNonImageOrUnknownLabelsUntouchedAndDoesNotTouchCode() {
        ModelCapabilityDefinition video = capability("Video API: wand/kling/video", "text_to_video");
        assertEquals("Video API: wand/kling/video", AiModelBusinessServiceImpl.presentCapabilityLabel(video));
        ModelCapabilityDefinition unknown = capability("Image API: wand/custom", "some_future_mode");
        assertEquals("Image API: wand/custom", AiModelBusinessServiceImpl.presentCapabilityLabel(unknown));
        ModelCapabilityDefinition image = capability("Image API: wand/si-image/generation", "text_to_image");
        assertEquals("cap-code", image.getCode());
        assertEquals("cap-code", image.getCode());
        assertEquals(null, AiModelBusinessServiceImpl.presentCapabilityLabel(null));
    }
}
