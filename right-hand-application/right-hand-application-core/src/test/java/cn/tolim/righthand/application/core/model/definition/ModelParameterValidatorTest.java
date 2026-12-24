package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
import cn.tolim.righthand.application.core.platform.domain.model.ModelProtocolBinding;
import cn.tolim.righthand.support.exception.ServiceException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import org.junit.jupiter.api.Test;

class ModelParameterValidatorTest {
    @Test
    void previewAppliesDefaultsAndOmitsDefaultsForForbiddenFields() {
        Map<String, Object> result = ModelParameterValidator.preview(
                definition(), new LinkedHashMap<>(Map.of("prompt", "draw", "size", "1024x1024")));

        assertEquals("1024x1024", result.get("size"));
        assertFalse(result.containsKey("area"));
        assertFalse(result.containsKey("aspect_ratio"));
        assertEquals("jpeg", result.get("output_format"));
        assertEquals("95", String.valueOf(result.get("output_compression")));
        assertEquals("1", String.valueOf(result.get("n")));
        assertEquals(false, result.get("aigc_watermark"));
    }

    @Test
    void previewKeepsAreaDefaultWhenSizeIsAutoOrAbsent() {
        Map<String, Object> auto = ModelParameterValidator.preview(
                definition(), new LinkedHashMap<>(Map.of("prompt", "draw", "size", "auto")));
        assertEquals("4K", auto.get("area"));

        Map<String, Object> absent =
                ModelParameterValidator.preview(definition(), new LinkedHashMap<>(Map.of("prompt", "draw")));
        assertEquals("4K", absent.get("area"));
    }

    @Test
    void previewOmitsCompressionDefaultForPng() {
        Map<String, Object> result = ModelParameterValidator.preview(
                definition(), new LinkedHashMap<>(Map.of("prompt", "draw", "output_format", "png")));

        assertEquals("png", result.get("output_format"));
        assertFalse(result.containsKey("output_compression"));
        assertEquals("4K", result.get("area"));
    }

    @Test
    void previewRejectsExplicitConflictingValues() {
        ServiceException area = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.preview(
                        definition(),
                        new LinkedHashMap<>(Map.of("prompt", "draw", "size", "1024x1024", "area", "4K"))));
        assertTrue(area.getMessage().startsWith("area："));

        ServiceException compression = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.preview(
                        definition(),
                        new LinkedHashMap<>(
                                Map.of("prompt", "draw", "output_format", "png", "output_compression", 95))));
        assertTrue(compression.getMessage().startsWith("output_compression："));
    }

    @Test
    void previewRejectsCountOutsideRange() {
        ServiceException failure = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.preview(
                        definition(), new LinkedHashMap<>(Map.of("prompt", "draw", "n", 11))));
        assertTrue(failure.getMessage().startsWith("n："));
    }

    @Test
    void rulesRejectOnlyKnownConflictingCombinations() {
        Map<String, Object> conflicting =
                new LinkedHashMap<>(Map.of("prompt", "draw", "size", "1024x1024", "area", "4K"));
        ServiceException failure = assertThrows(
                ServiceException.class, () -> ModelParameterValidator.validateRules(definition(), conflicting));
        assertTrue(failure.getMessage().startsWith("area："));

        Map<String, Object> valid = new LinkedHashMap<>(Map.of("prompt", "draw", "size", "1024x1024"));
        ModelParameterValidator.validateRules(definition(), valid);
    }

    @Test
    void materialRulesHonorRealReferenceCountsWithoutChangingWireValues() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(new ArrayList<>(List.of(
                field("prompt", "Prompt", "string"),
                field("negative_prompt", "Negative prompt", "string"),
                choices("aspect_ratio", "auto", "16:9", "9:16", "auto"))));
        ModelParameterRule negativeRule = new ModelParameterRule();
        negativeRule.setLabel("negative_prompt only for text-to-image");
        negativeRule.setMatch("all");
        negativeRule.setConditions(List.of(condition("materials.imageCount", "gt", 0)));
        ModelParameterRule.Action forbidden = new ModelParameterRule.Action();
        forbidden.setField("negative_prompt");
        forbidden.setOperator("forbidden");
        negativeRule.setActions(List.of(forbidden));
        ModelParameterRule autoRule = new ModelParameterRule();
        autoRule.setLabel("auto only with reference images");
        autoRule.setMatch("all");
        autoRule.setConditions(List.of(condition("materials.imageCount", "eq", 0)));
        ModelParameterRule.Action choices = new ModelParameterRule.Action();
        choices.setField("aspect_ratio");
        choices.setOperator("choices");
        choices.setValue(List.of("16:9", "9:16"));
        autoRule.setActions(List.of(choices));
        definition.setRules(List.of(negativeRule, autoRule));

        ServiceException forbiddenWithImage = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateRules(
                        definition,
                        new LinkedHashMap<>(Map.of(
                                "negative_prompt",
                                "text",
                                "aspect_ratio",
                                "auto",
                                "materials",
                                Map.of("imageCount", 2)))));
        assertTrue(forbiddenWithImage.getMessage().startsWith("negative_prompt："));

        ServiceException autoWithoutImage = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateRules(
                        definition,
                        new LinkedHashMap<>(Map.of("aspect_ratio", "auto", "materials", Map.of("imageCount", 0)))));
        assertTrue(autoWithoutImage.getMessage().startsWith("aspect_ratio："));

        ModelParameterValidator.validateRules(
                definition,
                new LinkedHashMap<>(Map.of(
                        "negative_prompt", "text", "aspect_ratio", "16:9", "materials", Map.of("imageCount", 0))));
        ModelParameterValidator.validateRules(
                definition, new LinkedHashMap<>(Map.of("aspect_ratio", "auto", "materials", Map.of("imageCount", 1))));
    }

    @Test
    void imageMaterialStatisticsCountDistinctRealReferences() {
        MediaImageGenerateRequest request = new MediaImageGenerateRequest();
        request.setReferenceImageUrl("https://files.test/a.png");
        request.setOptions(Map.of(
                "referenceImages",
                List.of("https://files.test/a.png", "https://files.test/b.png"),
                "image_list",
                List.of("https://files.test/c.png")));
        Map<String, Object> statistics = ModelMaterialStatistics.fromImageRequest(request);
        assertEquals(3, statistics.get("imageCount"));
        assertEquals(3, statistics.get("totalCount"));
        assertEquals(0, statistics.get("videoCount"));
    }

    @Test
    void tokenhubVideoRulesUseVerifiedFrameCounts() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(
                new ArrayList<>(List.of(field("prompt", "Prompt", "string"), field("settings", "Settings", "object"))));
        ModelProtocolBinding binding = new ModelProtocolBinding();
        binding.setProtocol("tokenhub-video");
        binding.setEnabled(true);
        definition.setBindings(List.of(binding));
        ModelParameterRule firstLast = new ModelParameterRule();
        firstLast.setLabel("first+last only 1080p");
        firstLast.setMatch("all");
        firstLast.setConditions(List.of(condition("materials.imageCount", "gte", 2)));
        ModelParameterRule.Action resolution = new ModelParameterRule.Action();
        resolution.setField("settings.resolution");
        resolution.setOperator("choices");
        resolution.setValue(List.of("1080p"));
        firstLast.setActions(List.of(resolution));
        definition.setRules(List.of(firstLast));
        AiModelConfigVo config = new AiModelConfigVo();
        config.setResolvedDefinition(definition);
        ModelInvocationResolver resolver = new ModelInvocationResolver(null, null);

        MediaVideoGenerateRequest request = new MediaVideoGenerateRequest();
        Map<String, Object> settings = new LinkedHashMap<>();
        settings.put("resolution", "720p");
        settings.put("duration", 5);
        Map<String, Object> options = new LinkedHashMap<>();
        options.put("settings", settings);
        options.put("lastFrameImageUrl", "https://files.test/last.png");
        request.setImageUrl("https://files.test/first.png");
        request.setOptions(options);
        ServiceException invalid =
                assertThrows(ServiceException.class, () -> resolver.validateVerifiedMaterials(config, request));
        assertTrue(invalid.getMessage().startsWith("settings.resolution："));

        settings.put("resolution", "1080p");
        resolver.validateVerifiedMaterials(config, request);

        // A single first frame is not subject to the first+last-frame restriction.
        settings.put("resolution", "720p");
        options.remove("lastFrameImageUrl");
        resolver.validateVerifiedMaterials(config, request);
    }

    @Test
    void footnoteIsLimitedToSixteenUnicodeCharacters() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(new ArrayList<>(List.of(field("footnote", "水印文字", "string"))));
        ModelParameterValidator.validateSuppliedValues(
                definition, new LinkedHashMap<>(Map.of("footnote", "😀".repeat(16))));
        ServiceException tooLong = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateSuppliedValues(
                        definition, new LinkedHashMap<>(Map.of("footnote", "😀".repeat(17)))));
        assertTrue(tooLong.getMessage().startsWith("footnote："));
    }

    @Test
    void hyImageSizeBoundsFollowOfficialWidthHeightAndAreaLimits() {
        ModelCapabilityDefinition nonPreview = hySizeDefinition(false);
        ModelParameterValidator.validateSuppliedValues(nonPreview, new LinkedHashMap<>(Map.of("size", "1024x1024")));
        ModelParameterValidator.validateSuppliedValues(nonPreview, new LinkedHashMap<>(Map.of("size", "256x256")));
        ModelParameterValidator.validateSuppliedValues(nonPreview, new LinkedHashMap<>(Map.of("size", "8192x512")));
        for (String invalid : List.of("2049x2049", "8192x1024", "255x1024", "8193x256", "auto")) {
            ServiceException failure = assertThrows(
                    ServiceException.class,
                    () -> ModelParameterValidator.validateSuppliedValues(
                            nonPreview, new LinkedHashMap<>(Map.of("size", invalid))),
                    "expected rejection for size " + invalid);
            assertTrue(failure.getMessage().startsWith("size："));
        }
        ModelCapabilityDefinition preview = hySizeDefinition(true);
        ModelParameterValidator.validateSuppliedValues(preview, new LinkedHashMap<>(Map.of("size", "4096x4096")));
        ServiceException overPreview = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateSuppliedValues(
                        preview, new LinkedHashMap<>(Map.of("size", "4096x4097"))));
        assertTrue(overPreview.getMessage().startsWith("size："));
    }

    private static ModelCapabilityDefinition hySizeDefinition(boolean preview) {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        List<ModelParameter> fields =
                new ArrayList<>(List.of(field("size", "尺寸", "string"), field("generate_max_pixels", "面积档位", "number")));
        if (preview) fields.add(field("session", "会话", "string"));
        definition.setParameters(fields);
        return definition;
    }

    @Test
    void seedreamCustomSizeRangeAndLayerDecompositionAreEnforced() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        ModelParameter size = field("size", "尺寸", "string");
        size.setDescription("图像尺寸：分辨率档位 1K / 1.5K / 2K，或宽 x 高像素值（两种方式不可混用）");
        size.setChoices(List.of("1K", "1.5K", "2K"));
        ModelParameter layer = field("layer_decomposition", "图层拆分", "boolean");
        definition.setParameters(new ArrayList<>(List.of(size, layer)));
        Map<String, Object> valid = new LinkedHashMap<>();
        valid.put("size", "1280x720");
        ModelParameterValidator.validateSuppliedValues(definition, valid);
        valid.put("size", "3840x240");
        ModelParameterValidator.validateSuppliedValues(definition, valid);
        for (String invalid : List.of("960x959", "2048x2258", "3841x240")) {
            Map<String, Object> bad = new LinkedHashMap<>();
            bad.put("size", invalid);
            ServiceException failure = assertThrows(
                    ServiceException.class,
                    () -> ModelParameterValidator.validateSuppliedValues(definition, bad),
                    "expected rejection for size " + invalid);
            assertTrue(failure.getMessage().startsWith("size："));
        }
        Map<String, Object> layerCustom = new LinkedHashMap<>();
        layerCustom.put("size", "1280x720");
        layerCustom.put("layer_decomposition", true);
        ServiceException layerFailure = assertThrows(
                ServiceException.class, () -> ModelParameterValidator.validateSuppliedValues(definition, layerCustom));
        assertTrue(layerFailure.getMessage().startsWith("size："));
        Map<String, Object> layerTier = new LinkedHashMap<>();
        layerTier.put("size", "2K");
        layerTier.put("layer_decomposition", true);
        ModelParameterValidator.validateSuppliedValues(definition, layerTier);
    }

    @Test
    void minimaxImageSizeAreaAndAspectAreEnforced() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(new ArrayList<>(List.of(
                field("size", "尺寸", "string"),
                field("aspect_ratio", "宽高比", "string"),
                field("area", "面积档位", "string"),
                field("output_compression", "压缩质量", "number"))));
        ModelParameterValidator.validateSuppliedValues(definition, new LinkedHashMap<>(Map.of("size", "2720x1536")));
        ModelParameterValidator.validateSuppliedValues(definition, new LinkedHashMap<>(Map.of("size", "auto")));
        ModelParameterValidator.validateSuppliedValues(definition, new LinkedHashMap<>(Map.of("aspect_ratio", "16:9")));
        ModelParameterValidator.validateSuppliedValues(definition, new LinkedHashMap<>(Map.of("aspect_ratio", "auto")));
        for (String invalid : List.of("800x800", "5000x5000", "4000x1000")) {
            ServiceException failure = assertThrows(
                    ServiceException.class,
                    () -> ModelParameterValidator.validateSuppliedValues(
                            definition, new LinkedHashMap<>(Map.of("size", invalid))),
                    "expected rejection for size " + invalid);
            assertTrue(failure.getMessage().startsWith("size："));
        }
        ServiceException aspect = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateSuppliedValues(
                        definition, new LinkedHashMap<>(Map.of("aspect_ratio", "301:100"))));
        assertTrue(aspect.getMessage().startsWith("aspect_ratio："));
        ServiceException tooWide = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateSuppliedValues(
                        definition, new LinkedHashMap<>(Map.of("aspect_ratio", "1:4"))));
        assertTrue(tooWide.getMessage().startsWith("aspect_ratio："));
    }

    @Test
    void hySkipLlmRulesRequireExplicitSingleMode() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(new ArrayList<>(List.of(
                choices("generation_mode", null, "single_realistic", "single_non_realistic", "multi"),
                field("skip_llm", "跳过模型改写", "object"))));
        ModelParameterRule required = new ModelParameterRule();
        required.setLabel("skip requires explicit mode");
        required.setMatch("all");
        required.setConditions(List.of(condition("skip_llm.value", "eq", true)));
        ModelParameterRule.Action requiredAction = new ModelParameterRule.Action();
        requiredAction.setField("generation_mode");
        requiredAction.setOperator("required");
        required.setActions(List.of(requiredAction));
        ModelParameterRule narrowed = new ModelParameterRule();
        narrowed.setLabel("skip only single modes");
        narrowed.setMatch("all");
        narrowed.setConditions(List.of(condition("skip_llm.value", "eq", true)));
        ModelParameterRule.Action choicesAction = new ModelParameterRule.Action();
        choicesAction.setField("generation_mode");
        choicesAction.setOperator("choices");
        choicesAction.setValue(List.of("single_realistic", "single_non_realistic"));
        narrowed.setActions(List.of(choicesAction));
        definition.setRules(List.of(required, narrowed));

        ServiceException missing = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateRules(
                        definition, new LinkedHashMap<>(Map.of("skip_llm", Map.of("value", true)))));
        assertTrue(missing.getMessage().startsWith("generation_mode："));

        ServiceException notSingle = assertThrows(
                ServiceException.class,
                () -> ModelParameterValidator.validateRules(
                        definition,
                        new LinkedHashMap<>(Map.of("skip_llm", Map.of("value", true), "generation_mode", "multi"))));
        assertTrue(notSingle.getMessage().startsWith("generation_mode："));

        ModelParameterValidator.validateRules(
                definition,
                new LinkedHashMap<>(Map.of("skip_llm", Map.of("value", true), "generation_mode", "single_realistic")));
        ModelParameterValidator.validateRules(definition, new LinkedHashMap<>(Map.of("generation_mode", "multi")));
    }

    private static ModelCapabilityDefinition definition() {
        ModelCapabilityDefinition definition = new ModelCapabilityDefinition();
        definition.setParameters(new ArrayList<>(List.of(
                field("prompt", "Prompt", "string"),
                number("n", "integer", "1", "10", "1", 1),
                field("size", "Size", "string"),
                field("aspect_ratio", "Aspect ratio", "string"),
                choices("area", "4K", "1K", "2K", "4K"),
                choices("output_format", "jpeg", "jpeg", "png", "webp"),
                number("output_compression", "number", "0", "100", "1", 95))));
        ModelParameter watermark = field("aigc_watermark", "Aigc watermark", "boolean");
        watermark.setChoices(List.of("true", "false"));
        watermark.setDefaultValue(false);
        definition.getParameters().add(watermark);
        definition.getParameters().get(0).setRequired(true);

        ModelParameterRule sizeRule = new ModelParameterRule();
        sizeRule.setLabel("size 为具体 WxH 时禁用 aspect_ratio 与 area");
        sizeRule.setMatch("all");
        sizeRule.setConditions(List.of(condition("size", "present"), condition("size", "neq", "auto")));
        sizeRule.setActions(List.of(new ModelParameterRule.Action(), new ModelParameterRule.Action()));
        sizeRule.getActions().get(0).setField("aspect_ratio");
        sizeRule.getActions().get(0).setOperator("forbidden");
        sizeRule.getActions().get(1).setField("area");
        sizeRule.getActions().get(1).setOperator("forbidden");

        ModelParameterRule pngRule = new ModelParameterRule();
        pngRule.setLabel("PNG 输出不使用 output_compression");
        pngRule.setMatch("all");
        pngRule.setConditions(List.of(condition("output_format", "eq", "png")));
        ModelParameterRule.Action compression = new ModelParameterRule.Action();
        compression.setField("output_compression");
        compression.setOperator("forbidden");
        pngRule.setActions(List.of(compression));
        definition.setRules(new ArrayList<>(List.of(sizeRule, pngRule)));
        return definition;
    }

    private static ModelParameter field(String name, String label, String type) {
        ModelParameter field = new ModelParameter();
        field.setName(name);
        field.setLabel(label);
        field.setType(type);
        return field;
    }

    private static ModelParameter number(
            String name, String type, String min, String max, String step, Object defaultValue) {
        ModelParameter field = field(name, name, type);
        field.setMinimum(new BigDecimal(min));
        field.setMaximum(new BigDecimal(max));
        field.setStep(new BigDecimal(step));
        field.setDefaultValue(defaultValue);
        return field;
    }

    private static ModelParameter choices(String name, String defaultValue, Object... values) {
        ModelParameter field = field(name, name, "string");
        field.setChoices(List.of(values));
        field.setDefaultValue(defaultValue);
        return field;
    }

    private static ModelParameterRule.Condition condition(String field, String operator) {
        ModelParameterRule.Condition condition = new ModelParameterRule.Condition();
        condition.setField(field);
        condition.setOperator(operator);
        return condition;
    }

    private static ModelParameterRule.Condition condition(String field, String operator, Object value) {
        ModelParameterRule.Condition condition = condition(field, operator);
        condition.setValue(value);
        return condition;
    }
}
