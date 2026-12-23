package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.support.exception.ServiceException;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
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
        request.setOptions(new LinkedHashMap<>(Map.of("resolution", "768P")));

        new ModelInvocationResolver(null, null).normalize(config, request);

        assertEquals("video_generation", request.getCapabilityCode());
        assertEquals("tokenhub-video", config.getProtocol());
        assertEquals("video_generation", config.getCapabilityCode());
    }

    @Test
    void tokenhubVideoEffectiveRulesRejectInvalidCombination() {
        ModelParameter duration = new ModelParameter();
        duration.setName("duration");
        duration.setType("number");
        duration.setChoices(List.of(5, 8, 10));
        ModelParameter quality = new ModelParameter();
        quality.setName("quality");
        quality.setType("string");
        quality.setChoices(List.of("720p", "1080p"));
        ModelParameterRule rule = new ModelParameterRule();
        rule.setMatch("all");
        ModelParameterRule.Condition condition = new ModelParameterRule.Condition();
        condition.setField("quality");
        condition.setOperator("eq");
        condition.setValue("1080p");
        rule.setConditions(List.of(condition));
        ModelParameterRule.Action action = new ModelParameterRule.Action();
        action.setField("duration");
        action.setOperator("choices");
        action.setValue(List.of(5, 8));
        rule.setActions(List.of(action));
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode("wand_pixverse_text_to_video");
        definition.setDefaultCapability(true);
        definition.setParameters(List.of(duration, quality));
        definition.setRules(List.of(rule));
        ModelProtocolBinding binding = new ModelProtocolBinding();
        binding.setCode("official");
        binding.setProtocol("tokenhub-video");
        binding.setDefaultBinding(true);
        definition.setBindings(List.of(binding));
        AiModelConfigVo config = new AiModelConfigVo();
        config.setId(1L);
        config.setModelType("video");
        config.setCapabilityCode("wand_pixverse_text_to_video");
        config.setBindingCode("official");
        config.setResolvedDefinition(definition);
        config.setProtocol("tokenhub-video");
        config.setModelExtraBodyJson("{}");
        MediaVideoGenerateRequest invalid = new MediaVideoGenerateRequest();
        invalid.setPrompt("a cat");
        invalid.setDurationSeconds(10);
        invalid.setOptions(new LinkedHashMap<>(Map.of("quality", "1080p")));

        assertThrows(ServiceException.class, () -> new ModelInvocationResolver(null, null).normalize(config, invalid));

        MediaVideoGenerateRequest valid = new MediaVideoGenerateRequest();
        valid.setPrompt("a cat");
        valid.setDurationSeconds(10);
        valid.setOptions(new LinkedHashMap<>(Map.of("quality", "720p")));
        new ModelInvocationResolver(null, null).normalize(config, valid);
        assertEquals(10, valid.getDurationSeconds());
    }

    @Test
    void tokenhubNativeMissingRequiredUserFieldIsRejected() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode("video_generation");
        definition.setDefaultCapability(true);
        definition.setParameters(List.of(parameter("content", "array", true), parameter("resolution", "string", true)));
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
        request.setPrompt("a cat");
        request.setDurationSeconds(5);
        assertThrows(ServiceException.class, () -> new ModelInvocationResolver(null, null).normalize(config, request));
    }

    @Test
    void tokenhubImageSchemaEnforcesChoicesRangeAndSkipsProtocolMessages() {
        ModelParameter ratio = new ModelParameter();
        ratio.setName("aspect_ratio");
        ratio.setType("string");
        ratio.setChoices(List.of("16:9", "1:1"));
        ModelParameter compression = new ModelParameter();
        compression.setName("output_compression");
        compression.setType("number");
        compression.setMinimum(new java.math.BigDecimal("0"));
        compression.setMaximum(new java.math.BigDecimal("100"));
        compression.setStep(new java.math.BigDecimal("1"));
        ModelParameter messages = new ModelParameter();
        messages.setName("messages");
        messages.setType("array");
        messages.setRequired(true);
        messages.setWidget("image");
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setCode("wand_hunyuan_image_v35_generation");
        definition.setDefaultCapability(true);
        definition.setParameters(List.of(messages, ratio, compression));
        ModelProtocolBinding binding = new ModelProtocolBinding();
        binding.setCode("official");
        binding.setProtocol("tokenhub-image");
        binding.setDefaultBinding(true);
        definition.setBindings(List.of(binding));
        AiModelConfigVo config = new AiModelConfigVo();
        config.setId(1L);
        config.setModelType("image");
        config.setCapabilityCode("wand_hunyuan_image_v35_generation");
        config.setBindingCode("official");
        config.setResolvedDefinition(definition);
        config.setProtocol("tokenhub-image");
        config.setModelExtraBodyJson("{}");
        MediaImageGenerateRequest valid = new MediaImageGenerateRequest();
        valid.setPrompt("draw a cat");
        valid.setSize("1024x1024");
        valid.setOptions(new LinkedHashMap<>(Map.of("aspectRatio", "16:9", "output_compression", 95)));
        new ModelInvocationResolver(null, null).normalize(config, valid);

        MediaImageGenerateRequest badRatio = new MediaImageGenerateRequest();
        badRatio.setPrompt("draw a cat");
        badRatio.setOptions(new LinkedHashMap<>(Map.of("aspectRatio", "3:2")));
        assertThrows(ServiceException.class, () -> new ModelInvocationResolver(null, null).normalize(config, badRatio));

        MediaImageGenerateRequest badCompression = new MediaImageGenerateRequest();
        badCompression.setPrompt("draw a cat");
        badCompression.setOptions(new LinkedHashMap<>(Map.of("output_compression", 101)));
        assertThrows(
                ServiceException.class,
                () -> new ModelInvocationResolver(null, null).normalize(config, badCompression));

        MediaImageGenerateRequest undeclaredOption = new MediaImageGenerateRequest();
        undeclaredOption.setPrompt("draw a cat");
        undeclaredOption.setOptions(new LinkedHashMap<>(Map.of("background", "transparent")));
        ServiceException rejected = assertThrows(
                ServiceException.class,
                () -> new ModelInvocationResolver(null, null).normalize(config, undeclaredOption));
        org.junit.jupiter.api.Assertions.assertTrue(rejected.getMessage().contains("background"));

        MediaImageGenerateRequest undeclaredAlias = new MediaImageGenerateRequest();
        undeclaredAlias.setPrompt("draw a cat");
        undeclaredAlias.setOptions(new LinkedHashMap<>(Map.of("duration", 5)));
        assertThrows(
                ServiceException.class,
                () -> new ModelInvocationResolver(null, null).normalize(config, undeclaredAlias));
    }

    private static ModelParameter parameter(String name, String type, boolean required) {
        ModelParameter parameter = new ModelParameter();
        parameter.setName(name);
        parameter.setType(type);
        parameter.setRequired(required);
        return parameter;
    }
}
