package cn.tolim.righthand.application.core.media.util;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelInputCapabilityValidatorTest {
    @Test
    void rejectsNegativeDurationWhenSchemaDoesNotDeclareAutomaticDuration() {
        AiModelConfigVo model = modelWithDurationChoices(List.of(5, 10));
        MediaVideoGenerateRequest request = requestWithDurationOption(-1);

        assertThrows(
                RuntimeException.class,
                () -> ModelInputCapabilityValidator.validateAutomaticDurationSelection(model, request));
    }

    @Test
    void allowsMinusOneOnlyWhenEffectiveSchemaDeclaresIt() {
        AiModelConfigVo model = modelWithDurationChoices(List.of(-1, 5, 10));
        MediaVideoGenerateRequest request = requestWithDurationOption(-1);

        assertDoesNotThrow(() -> ModelInputCapabilityValidator.validateAutomaticDurationSelection(model, request));
    }

    @Test
    void allowsPositiveDurationRegardlessOfAutomaticSupport() {
        AiModelConfigVo model = modelWithDurationChoices(List.of(5, 10));
        MediaVideoGenerateRequest request = requestWithDurationOption(8);

        assertDoesNotThrow(() -> ModelInputCapabilityValidator.validateAutomaticDurationSelection(model, request));
    }

    private static AiModelConfigVo modelWithDurationChoices(List<Object> choices) {
        ModelParameter duration = new ModelParameter();
        duration.setName("duration");
        duration.setType("number");
        duration.setChoices(new ArrayList<>(choices));
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(new ArrayList<>(List.of(duration)));
        AiModelConfigVo model = new AiModelConfigVo();
        model.setModelCode("test-video");
        model.setResolvedDefinition(definition);
        return model;
    }

    private static MediaVideoGenerateRequest requestWithDurationOption(Object value) {
        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        request.setOptions(new LinkedHashMap<>(Map.of("duration", value)));
        return request;
    }
}
