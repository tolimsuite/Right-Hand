package cn.tolim.righthand.application.core.heart;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;

import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import com.baomidou.mybatisplus.annotation.TableField;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class HeartModelCapabilityHydratorTest {
    @Test
    void copiesHeartPresentationAndCapabilityJsonOntoTheRuntimeView() {
        HeartModelRouteService routes = mock(HeartModelRouteService.class);
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode("text_to_video");
        definition.setLabel("文生视频");
        definition.setGenerateMode("text_to_video");
        definition.setEnabled(true);
        definition.setDefaultCapability(true);
        ModelProtocolBinding binding = new ModelProtocolBinding();
        binding.setCode("default");
        binding.setProtocol("seedance:video");
        binding.setEnabled(true);
        binding.setDefaultBinding(true);
        binding.setCapability(Map.of("durationOptions", List.of(5, 10, 15), "aspectRatioOptions", List.of("16:9")));
        binding.setPresentation(Map.of(
                "supportsDuration", true,
                "defaultDurationSeconds", 10,
                "supportsImageInput", true));
        definition.setBindings(List.of(binding));
        when(routes.definitionsByRouteKey(List.of("volcengine:doubao-seedance-2-5-260628")))
                .thenReturn(Map.of("volcengine:doubao-seedance-2-5-260628", List.of(definition)));
        RightHandAiModel model = new RightHandAiModel();
        model.setId(7L);
        model.setModelType("video");
        model.setHeartRouteKey("volcengine:doubao-seedance-2-5-260628");

        new HeartModelCapabilityHydrator(routes).hydrate(model);

        assertEquals(List.of(definition), model.getCapabilities());
        assertTrue(model.getStructuredCapabilities());
        assertEquals(Boolean.TRUE, model.getSupportsDuration());
        assertEquals(Integer.valueOf(10), model.getDefaultDurationSeconds());
        assertEquals(Boolean.TRUE, model.getSupportsImageInput());
        assertTrue(model.getCapabilityJson().contains("durationOptions"));
    }

    @Test
    void legacyCapabilityColumnsAreNotMappedToTheDatabase() throws Exception {
        for (String field : List.of(
                "capabilityJson",
                "paramMappingJson",
                "supportsDuration",
                "supportsAspectRatio",
                "supportsSizePreset",
                "maxOutputCount",
                "defaultDurationSeconds")) {
            TableField mapped = RightHandAiModel.class.getDeclaredField(field).getAnnotation(TableField.class);
            assertFalse(mapped.exist(), field);
        }
    }
}
