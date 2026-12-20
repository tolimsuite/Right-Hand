package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import java.util.List;
import org.junit.jupiter.api.Test;

class TokenHubSchemaValidationCompatibilityTest {
    @Test
    void tokenhubNativeRequiredFieldsDoNotBlockRightHandNormalization() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode("video_generation");
        definition.setDefaultCapability(true);
        definition.setParameters(List.of(
                parameter("content", "array", true),
                parameter("resolution", "string", true),
                parameter("duration", "number", true)));
        ModelProtocolBinding binding = new ModelProtocolBinding();
        binding.setCode("official");
        binding.setProtocol("tokenhub-video");
        binding.setDefaultBinding(true);
        definition.setBindings(List.of(binding));

        AiModelConfigVo config = new AiModelConfigVo();
        config.setId(1L);
        config.setModelType("video");
        config.setCapabilityCode("video_generation");
        config.setBindingCode("official");
        config.setResolvedDefinition(definition);
        config.setProtocol("tokenhub-video");
        config.setModelExtraBodyJson("{}");

        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        request.setPrompt("a cat walking through rain");
        request.setDurationSeconds(5);

        new ModelInvocationResolver(null, null).normalize(config, request);

        assertEquals("video_generation", request.getCapabilityCode());
        assertEquals("tokenhub-video", config.getProtocol());
        assertEquals("video_generation", config.getCapabilityCode());
    }

    private static ModelParameter parameter(String name, String type, boolean required) {
        ModelParameter parameter = new ModelParameter();
        parameter.setName(name);
        parameter.setType(type);
        parameter.setRequired(required);
        return parameter;
    }
}
