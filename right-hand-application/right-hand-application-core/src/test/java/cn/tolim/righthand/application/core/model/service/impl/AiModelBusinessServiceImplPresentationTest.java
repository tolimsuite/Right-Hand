package cn.tolim.righthand.application.core.model.service.impl;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

import java.util.LinkedHashMap;
import java.util.Map;
import org.junit.jupiter.api.Test;

class AiModelBusinessServiceImplPresentationTest {
    @Test
    void keepsEveryHeartPresentationKeyForTheUserProjection() {
        Map<String, Object> presentation = new LinkedHashMap<>();
        presentation.put("supportsTextInput", true);
        presentation.put("maxOutputCount", 1);
        presentation.put("maxReferenceImages", 30);
        presentation.put("supportsReferenceAudio", true);

        Map<String, Object> visible = AiModelBusinessServiceImpl.clientCapabilityPresentation(presentation);

        assertEquals(presentation, visible);
        visible.put("maxOutputCount", 2);
        assertEquals(1, presentation.get("maxOutputCount"));
    }

    @Test
    void emptyPresentationStaysAbsent() {
        assertNull(AiModelBusinessServiceImpl.clientCapabilityPresentation(null));
        assertNull(AiModelBusinessServiceImpl.clientCapabilityPresentation(Map.of()));
    }
}
