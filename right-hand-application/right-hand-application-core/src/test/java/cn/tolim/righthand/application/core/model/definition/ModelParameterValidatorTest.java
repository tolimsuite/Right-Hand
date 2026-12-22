package cn.tolim.righthand.application.core.model.definition;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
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
