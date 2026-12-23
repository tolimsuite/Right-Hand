package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelSchemaPresentationAspectRatioAliasTest {
    @Test
    void projectsVendorRatioAliasIntoCapabilitySupportAndChoices() {
        ModelParameter ratio = new ModelParameter();
        ratio.setName("ratio");
        ratio.setType("string");
        ratio.setWidget("aspect-ratio");
        ratio.setChoices(List.of("16:9", "9:16"));
        ratio.setDefaultValue("16:9");
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode("video_generation");
        definition.setParameters(List.of(ratio));
        AiModelConfigVo target = new AiModelConfigVo();
        target.setCapabilityJson("{}");
        target.setSupportsAspectRatio(null);

        ModelSchemaPresentation.apply(target, definition);

        assertEquals(Boolean.TRUE, target.getSupportsAspectRatio());
        assertEquals("16:9", target.getDefaultAspectRatio());
        Map<?, ?> capability = com.alibaba.fastjson2.JSON.parseObject(target.getCapabilityJson());
        assertEquals(List.of("16:9", "9:16"), capability.get("aspectRatioOptions"));
        assertTrue(Boolean.TRUE.equals(target.getSupportsAspectRatio()));
    }
}
