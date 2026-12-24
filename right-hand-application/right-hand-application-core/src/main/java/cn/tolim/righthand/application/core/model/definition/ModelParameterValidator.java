package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.media.service.MediaPreparationErrorCode;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class ModelParameterValidator {
    private static final Set<String> TYPES = Set.of("string", "number", "integer", "boolean", "object", "array");
    private static final Set<String> CONDITIONS = Set.of(
            "present",
            "absent",
            "eq",
            "neq",
            "in",
            "gt",
            "gte",
            "lt",
            "lte",
            "count_gt",
            "count_gte",
            "count_lt",
            "count_lte");
    private static final Set<String> ACTIONS =
            Set.of("required", "forbidden", "fixed", "minimum", "maximum", "choices", "maximum_sum");
    private static final Set<String> RESERVED = Set.of(
            "__proto__",
            "prototype",
            "constructor",
            "apiKey",
            "apiSecret",
            "authorization",
            "userId",
            "operatorAdminId",
            "modelName",
            "capabilityCode",
            "projectId",
            "episodeId",
            "recordId",
            "category",
            "bizTaskId",
            "bizTaskType",
            "parentTaskId",
            "callId",
            "taskPromptDigest",
            "resolvedReferenceVideos");

    private ModelParameterValidator() {}

    public static void validateDefinition(ModelCapabilityDefinition definition) {
        if (definition == null)
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.1"));
        Set<String> paths = new HashSet<>();
        validateFields(definition.getParameters(), "", paths, 0);
        paths.addAll(ModelMaterialStatistics.FIELDS);
        if (definition.getRules() == null) {
            validateBusinessDefaults(definition, Map.of());
            return;
        }
        if (definition.getRules().size() > 100)
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.2"));
        for (ModelParameterRule rule : definition.getRules()) {
            if (rule == null
                    || rule.getMatch() == null
                    || !Set.of("all", "any").contains(rule.getMatch())
                    || rule.getConditions() == null
                    || rule.getConditions().isEmpty()
                    || rule.getActions() == null
                    || rule.getActions().isEmpty())
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.3"));
            for (ModelParameterRule.Condition condition : rule.getConditions()) {
                validateCondition(condition, paths, 0);
                validateConditionType(definition, condition);
            }
            for (ModelParameterRule.Action action : rule.getActions()) {
                if (action == null
                        || !paths.contains(action.getField())
                        || action.getOperator() == null
                        || !ACTIONS.contains(action.getOperator()))
                    fail(Messages.get("error.application_core.model.definition.model_parameter_validator.4"));
                if (Set.of("minimum", "maximum").contains(action.getOperator())) decimal(action.getValue());
                if (ModelMaterialStatistics.isField(action.getField())
                        && !Set.of("minimum", "maximum").contains(action.getOperator()))
                    fail(Messages.get("error.application_core.model.definition.model_parameter_validator.5"));
                if ("maximum_sum".equals(action.getOperator())) {
                    decimal(action.getValue());
                    if (!ModelMaterialStatistics.isField(action.getValueField()))
                        fail(Messages.get("error.application_core.model.definition.model_parameter_validator.6"));
                    ModelParameter field = fieldAt(definition.getParameters(), action.getField());
                    if (field == null || !Set.of("number", "integer").contains(field.getType()))
                        fail(Messages.get("error.application_core.model.definition.model_parameter_validator.7"));
                }
                if ("choices".equals(action.getOperator()) && !(action.getValue() instanceof List<?>))
                    fail(Messages.get("error.application_core.model.definition.model_parameter_validator.8"));
                if (ModelMaterialStatistics.usesStatistics(rule) && "fixed".equals(action.getOperator()))
                    fail(Messages.get("error.application_core.model.definition.model_parameter_validator.9"));
                validateActionValue(definition, action);
            }
            validateActionConflicts(rule.getActions());
        }
        Map<String, List<ModelParameterRule.Action>> matchingRules = new LinkedHashMap<>();
        for (var rule : definition.getRules()) {
            String key = rule.getMatch() + JSON.toJSONString(rule.getConditions());
            matchingRules.computeIfAbsent(key, ignored -> new ArrayList<>()).addAll(rule.getActions());
        }
        matchingRules.values().forEach(ModelParameterValidator::validateActionConflicts);
        validateBusinessDefaults(definition, Map.of());
    }

    private static void validateActionValue(ModelCapabilityDefinition definition, ModelParameterRule.Action action) {
        ModelParameter field = fieldAt(definition.getParameters(), action.getField());
        if (field == null) return;
        if (Set.of("minimum", "maximum").contains(action.getOperator())
                && Set.of("object", "boolean").contains(field.getType()))
            failField(
                    action.getField(),
                    Messages.get("error.application_core.model.definition.model_parameter_validator.10"));
        if ("fixed".equals(action.getOperator())) {
            if (action.getValue() == null)
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.11"));
            checkValue(field, action.getValue(), action.getField());
        }
        if ("choices".equals(action.getOperator())) {
            List<?> choices = (List<?>) action.getValue();
            if (choices.isEmpty())
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.12"));
            ModelParameter item = "array".equals(field.getType()) ? field.getItems() : field;
            for (Object choice : choices) checkValue(item, choice, action.getField());
        }
    }

    private static void validateConditionType(
            ModelCapabilityDefinition definition, ModelParameterRule.Condition condition) {
        if (condition.getMatch() != null) {
            condition.getConditions().forEach(child -> validateConditionType(definition, child));
            return;
        }
        ModelParameter field = fieldAt(definition.getParameters(), condition.getField());
        if (field == null) return;
        String operator = condition.getOperator();
        if (Set.of("gt", "gte", "lt", "lte").contains(operator)
                && !Set.of("integer", "number").contains(field.getType()))
            failField(
                    condition.getField(),
                    Messages.get("error.application_core.model.definition.model_parameter_validator.13"));
        if (operator.startsWith("count_") && !Set.of("array", "string").contains(field.getType()))
            failField(
                    condition.getField(),
                    Messages.get("error.application_core.model.definition.model_parameter_validator.14"));
    }

    private static void validateActionConflicts(List<ModelParameterRule.Action> actions) {
        Map<String, List<ModelParameterRule.Action>> fields = new LinkedHashMap<>();
        actions.forEach(action -> fields.computeIfAbsent(action.getField(), ignored -> new ArrayList<>())
                .add(action));
        fields.forEach((field, constraints) -> {
            boolean required = constraints.stream().anyMatch(action -> "required".equals(action.getOperator()));
            boolean forbidden = constraints.stream().anyMatch(action -> "forbidden".equals(action.getOperator()));
            List<Object> fixed = constraints.stream()
                    .filter(action -> "fixed".equals(action.getOperator()))
                    .map(ModelParameterRule.Action::getValue)
                    .toList();
            if (forbidden && (required || fixed.stream().anyMatch(value -> !empty(value))))
                failField(field, Messages.get("error.application_core.model.definition.model_parameter_validator.15"));
            if (!fixed.isEmpty() && fixed.stream().anyMatch(value -> !same(value, fixed.get(0))))
                failField(field, Messages.get("error.application_core.model.definition.model_parameter_validator.16"));
            BigDecimal minimum = constraints.stream()
                    .filter(action -> "minimum".equals(action.getOperator()))
                    .map(action -> decimal(action.getValue()))
                    .max(BigDecimal::compareTo)
                    .orElse(null);
            BigDecimal maximum = constraints.stream()
                    .filter(action -> "maximum".equals(action.getOperator()))
                    .map(action -> decimal(action.getValue()))
                    .min(BigDecimal::compareTo)
                    .orElse(null);
            if (minimum != null && maximum != null && minimum.compareTo(maximum) > 0)
                failField(field, Messages.get("error.application_core.model.definition.model_parameter_validator.17"));
            var choiceSets = constraints.stream()
                    .filter(action -> "choices".equals(action.getOperator()))
                    .map(action -> (List<?>) action.getValue())
                    .toList();
            if (!choiceSets.isEmpty()
                    && choiceSets.get(0).stream()
                            .noneMatch(value -> choiceSets.stream().allMatch(choices -> allowed(value, choices))))
                failField(field, Messages.get("error.application_core.model.definition.model_parameter_validator.18"));
            for (Object value : fixed) {
                if (minimum != null && magnitude(value).compareTo(minimum) < 0
                        || maximum != null && magnitude(value).compareTo(maximum) > 0
                        || choiceSets.stream().anyMatch(choices -> !allowed(value, choices)))
                    failField(
                            field,
                            Messages.get("error.application_core.model.definition.model_parameter_validator.19"));
            }
        });
    }

    private static void validateCondition(ModelParameterRule.Condition condition, Set<String> paths, int depth) {
        if (condition == null || depth > 8)
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.20"));
        if (condition.getMatch() != null) {
            if (!Set.of("all", "any").contains(condition.getMatch())
                    || condition.getConditions() == null
                    || condition.getConditions().isEmpty()
                    || condition.getConditions().size() > 100)
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.21"));
            for (var child : condition.getConditions()) validateCondition(child, paths, depth + 1);
            return;
        }
        if (!paths.contains(condition.getField())
                || condition.getOperator() == null
                || !CONDITIONS.contains(condition.getOperator()))
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.22"));
        String operator = condition.getOperator();
        if (operator.startsWith("count_") || Set.of("gt", "gte", "lt", "lte").contains(operator))
            decimal(condition.getValue());
        if ("in".equals(operator) && !(condition.getValue() instanceof List<?>))
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.23"));
    }

    public static Set<String> parameterPaths(ModelCapabilityDefinition definition) {
        Set<String> paths = new HashSet<>();
        validateFields(definition.getParameters(), "", paths, 0);
        return paths;
    }

    public static void validateBusinessDefaults(ModelCapabilityDefinition definition, Map<String, Object> values) {
        if (values == null) return;
        ModelCapabilityDefinition partial =
                JSON.parseObject(JSON.toJSONString(definition), ModelCapabilityDefinition.class);
        optionalFields(partial.getParameters());
        partial.setRules(safe(partial.getRules()).stream()
                .map(rule -> {
                    rule.setActions(rule.getActions().stream()
                            .filter(action -> !"required".equals(action.getOperator()))
                            .toList());
                    return rule;
                })
                .filter(rule -> !rule.getActions().isEmpty())
                .toList());
        declaredValues(partial.getParameters(), values, "");
        normalize(partial, JSON.parseObject(JSON.toJSONString(values)), true);
    }

    private static final Set<String> NON_USER_SCHEMA_FIELDS = Set.of(
            "prompt",
            "text",
            "ttsText",
            "messages",
            "contents",
            "content",
            "images",
            "image",
            "image_list",
            "image_url",
            "imageUrl",
            "referenceImageUrl",
            "element_list",
            "input",
            "inputs",
            "first_frame",
            "last_frame",
            "first_frame_image",
            "last_frame_image",
            "first_frame_img",
            "last_frame_img",
            "img_id",
            "img_ids",
            "image_references",
            "subjects",
            "submitted",
            "videos");

    /**
     * Validates values a client actually supplied against the effective Heart schema. Used for tokenhub-*
     * protocols where RightHand cannot map every vendor field onto request DTO properties, but still must
     * enforce choices/min/max/step/type and required fields before forwarding. Never injects defaults.
     */
    public static void validateSuppliedValues(ModelCapabilityDefinition definition, Map<String, Object> values) {
        if (definition == null || values == null) return;
        for (ModelParameter field : safe(definition.getParameters())) {
            if (field == null || field.getName() == null || NON_USER_SCHEMA_FIELDS.contains(field.getName())) continue;
            if ("hidden".equalsIgnoreCase(field.getWidget())) continue;
            Object value = values.get(field.getName());
            if (empty(value)) {
                if (Boolean.TRUE.equals(field.getRequired()) && field.getDefaultValue() == null)
                    failField(
                            field.getName(),
                            Messages.get("error.application_core.model.definition.model_parameter_validator.47"));
                continue;
            }
            checkValue(field, value, field.getName());
        }
        validateOfficialImageSize(definition, values);
        validateSeedreamImageSize(definition, values);
        validateMinimaxImageSize(definition, values);
    }

    private static boolean allowsCustomSize(ModelParameter field) {
        String text = (field.getDescription() == null ? "" : field.getDescription()) + " "
                + (field.getLabel() == null ? "" : field.getLabel());
        return text.toLowerCase(java.util.Locale.ROOT).matches(".*width\\s*[x×*]\\s*height.*")
                || text.matches(".*宽\\s*[x×*]\\s*高.*");
    }

    /**
     * Seedream family (size + layer_decomposition): official custom W×H total pixels [921600, 4624220],
     * aspect ratio [1/16, 16]; layer decomposition accepts resolution tiers only.
     */
    private static void validateSeedreamImageSize(ModelCapabilityDefinition definition, Map<String, Object> values) {
        Set<String> names = new java.util.HashSet<>();
        for (ModelParameter field : safe(definition.getParameters()))
            if (field != null && field.getName() != null) names.add(field.getName());
        if (!names.contains("size") || !names.contains("layer_decomposition")) return;
        if (!(values.get("size") instanceof String raw) || raw.isBlank()) return;
        String normalized = raw.trim().replace('×', 'x').replace('*', 'x').replace('X', 'x');
        if (!normalized.matches("\\d+\\s*x\\s*\\d+")) return;
        Object layerRaw = values.get("layer_decomposition");
        boolean layer = Boolean.TRUE.equals(layerRaw) || "true".equalsIgnoreCase(String.valueOf(layerRaw));
        if (layer)
            failField("size", Messages.get("error.application_core.model.definition.model_parameter_validator.59"));
        String[] parts = normalized.split("\\s*x\\s*");
        long width;
        long height;
        try {
            width = Long.parseLong(parts[0].trim());
            height = Long.parseLong(parts[1].trim());
        } catch (NumberFormatException invalid) {
            failField("size", Messages.get("error.application_core.model.definition.model_parameter_validator.60"));
            return;
        }
        long pixels = width * height;
        double ratio = height == 0 ? 0 : (double) width / height;
        if (width <= 0 || height <= 0 || pixels < 921_600L || pixels > 4_624_220L || ratio < 1.0 / 16 || ratio > 16) {
            failField("size", Messages.get("error.application_core.model.definition.model_parameter_validator.60"));
        }
    }

    /**
     * Hy-Image-3.5 family (size + generate_max_pixels): official width/height [256, 8192],
     * area ≤ 4194304 (non-preview / 2K) or 16777216 (preview / 4K). Identified structurally, not by model code.
     */
    private static void validateOfficialImageSize(ModelCapabilityDefinition definition, Map<String, Object> values) {
        List<ModelParameter> fields = safe(definition.getParameters());
        Set<String> names = new java.util.HashSet<>();
        for (ModelParameter field : fields) if (field != null && field.getName() != null) names.add(field.getName());
        if (!names.contains("size") || !names.contains("generate_max_pixels")) return;
        Object rawSize = values.get("size");
        if (!(rawSize instanceof String size) || size.isBlank()) return;
        String normalized = size.trim().replace('×', 'x').replace('*', 'x').replace('X', 'x');
        if (!normalized.matches("\\d{1,6}x\\d{1,6}")) {
            failField(
                    "size",
                    Messages.get("error.application_core.model.definition.model_parameter_validator.58", 4194304L));
            return;
        }
        String[] parts = normalized.split("x", 2);
        long width;
        long height;
        try {
            width = Long.parseLong(parts[0]);
            height = Long.parseLong(parts[1]);
        } catch (NumberFormatException invalid) {
            failField(
                    "size",
                    Messages.get("error.application_core.model.definition.model_parameter_validator.58", 4194304L));
            return;
        }
        long maxArea = names.contains("session") ? 16_777_216L : 4_194_304L;
        if (width < 256 || width > 8192 || height < 256 || height > 8192 || width * height > maxArea) {
            failField(
                    "size",
                    Messages.get("error.application_core.model.definition.model_parameter_validator.58", maxArea));
        }
    }

    /**
     * Minimax H3-Image family (size + area + output_compression): official custom W×H area [655360, 20000000],
     * aspect ratio [1:3, 3:1]; aspect_ratio X:Y with 1..300 integers and ratio [1:3, 3:1]; auto is allowed.
     */
    private static void validateMinimaxImageSize(ModelCapabilityDefinition definition, Map<String, Object> values) {
        Set<String> names = new java.util.HashSet<>();
        for (ModelParameter field : safe(definition.getParameters()))
            if (field != null && field.getName() != null) names.add(field.getName());
        if (!names.contains("size") || !names.contains("area") || !names.contains("output_compression")) return;
        Object rawSize = values.get("size");
        if (rawSize instanceof String sizeText && !sizeText.isBlank() && !"auto".equalsIgnoreCase(sizeText.trim())) {
            String normalized =
                    sizeText.trim().replace('×', 'x').replace('*', 'x').replace('X', 'x');
            boolean matches = normalized.matches("\\d+\\s*x\\s*\\d+");
            long width = 0;
            long height = 0;
            if (matches) {
                String[] parts = normalized.split("\\s*x\\s*");
                try {
                    width = Long.parseLong(parts[0].trim());
                    height = Long.parseLong(parts[1].trim());
                } catch (NumberFormatException invalid) {
                    width = 0;
                    height = 0;
                }
            }
            long pixels = width * height;
            double ratio = height <= 0 ? 0 : (double) width / height;
            if (!matches
                    || width <= 0
                    || height <= 0
                    || pixels < 655_360L
                    || pixels > 20_000_000L
                    || ratio < 1.0 / 3
                    || ratio > 3) {
                failField("size", Messages.get("error.application_core.model.definition.model_parameter_validator.62"));
            }
        }
        Object rawRatio = values.get("aspect_ratio");
        if (rawRatio == null) rawRatio = values.get("aspectRatio");
        if (rawRatio instanceof String ratioText
                && !ratioText.isBlank()
                && !"auto".equalsIgnoreCase(ratioText.trim())) {
            boolean matches = ratioText.trim().matches("\\d+\\s*:\\s*\\d+");
            long rw = 0;
            long rh = 0;
            if (matches) {
                String[] parts = ratioText.trim().split("\\s*:\\s*");
                try {
                    rw = Long.parseLong(parts[0].trim());
                    rh = Long.parseLong(parts[1].trim());
                } catch (NumberFormatException invalid) {
                    rw = 0;
                    rh = 0;
                }
            }
            double ratio = rh <= 0 ? 0 : (double) rw / rh;
            if (!matches || rw < 1 || rw > 300 || rh < 1 || rh > 300 || ratio < 1.0 / 3 || ratio > 3) {
                failField(
                        "aspect_ratio",
                        Messages.get("error.application_core.model.definition.model_parameter_validator.61"));
            }
        }
    }

    public static void validateKnownSubset(ModelCapabilityDefinition definition, Map<String, Object> values) {
        if (definition == null || values == null) return;
        ModelCapabilityDefinition partial =
                JSON.parseObject(JSON.toJSONString(definition), ModelCapabilityDefinition.class);
        optionalFields(partial.getParameters());
        declaredValues(partial.getParameters(), values, "");
        checkFields(partial.getParameters(), values, "");

        List<ModelParameterRule.Action> actions = new ArrayList<>();
        for (ModelParameterRule rule : safe(definition.getRules())) {
            if (knownRuleTruth(rule, values) == KnownTruth.TRUE) {
                actions.addAll(rule.getActions());
            }
        }

        Map<String, Object> fixed = new LinkedHashMap<>();
        for (ModelParameterRule.Action action : actions) {
            if (!"fixed".equals(action.getOperator())) continue;
            if (fixed.containsKey(action.getField()) && !same(fixed.get(action.getField()), action.getValue())) {
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.16"));
            }
            fixed.put(action.getField(), action.getValue());
            Object requested = read(values, action.getField());
            if (knownPath(values, action.getField()) && !same(requested, action.getValue())) {
                failField(
                        action.getField(),
                        Messages.get("error.application_core.model.definition.model_parameter_validator.24"));
            }
        }
        for (ModelParameterRule.Action action : actions) {
            validateKnownAction(action, values);
        }
    }

    private static void optionalFields(List<ModelParameter> fields) {
        for (var field : safe(fields)) {
            field.setRequired(false);
            optionalFields(field.getProperties());
            if (field.getItems() != null) optionalFields(List.of(field.getItems()));
        }
    }

    private static ModelParameter fieldAt(List<ModelParameter> fields, String path) {
        ModelParameter result = null;
        for (String part : path.split("\\.")) {
            result = safe(fields).stream()
                    .filter(field -> Objects.equals(field.getName(), part))
                    .findFirst()
                    .orElse(null);
            if (result == null) return null;
            fields = result.getProperties();
        }
        return result;
    }

    private static void declaredValues(List<ModelParameter> fields, Map<?, ?> values, String prefix) {
        for (var entry : values.entrySet()) {
            ModelParameter field = safe(fields).stream()
                    .filter(item -> Objects.equals(item.getName(), entry.getKey()))
                    .findFirst()
                    .orElse(null);
            if (field == null)
                failField(
                        prefix + entry.getKey(),
                        Messages.get("error.application_core.model.definition.model_parameter_validator.25"));
            if (field.getAlternatives() != null && !field.getAlternatives().isEmpty()) {
                checkValue(field, entry.getValue(), prefix + field.getName());
                continue;
            }
            if (entry.getValue() instanceof Map<?, ?> nested && "object".equals(field.getType()))
                declaredValues(field.getProperties(), nested, prefix + field.getName() + ".");
        }
    }

    private static void validateFields(List<ModelParameter> fields, String prefix, Set<String> paths, int depth) {
        if (fields == null) return;
        if (depth > 16 || fields.size() > 100)
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.26"));
        for (ModelParameter field : fields) {
            if (field == null
                    || field.getName() == null
                    || !field.getName().matches("[a-zA-Z][a-zA-Z0-9_]*")
                    || reserved(field.getName(), depth)
                    || field.getType() == null
                    || !TYPES.contains(field.getType()))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.27"));
            String path = prefix + field.getName();
            if (!paths.add(path))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.28"));
            if (field.getAlternatives() != null) {
                if (field.getAlternatives().isEmpty() || field.getAlternatives().size() > 16)
                    fail(Messages.get("error.application_core.model.definition.model_parameter_validator.29"));
                for (var alternative : field.getAlternatives())
                    validateFields(List.of(alternative), "", new HashSet<>(), depth + 1);
            }
            if (field.getMinimum() != null
                    && field.getMaximum() != null
                    && field.getMinimum().compareTo(field.getMaximum()) > 0)
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.30"));
            if (field.getStep() != null && field.getStep().signum() <= 0)
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.31"));
            String role = ModelMaterialValidator.materialRole(field);
            boolean timedMedia = "reference_video".equals(role) || "reference_audio".equals(role);
            if (role != null
                    && !Set.of(
                                    "first_frame",
                                    "last_frame",
                                    "reference_image",
                                    "reference_video",
                                    "reference_audio",
                                    "mask")
                            .contains(role))
                failField(path, Messages.get("error.application_core.model.definition.model_parameter_validator.32"));
            if (role != null && !Set.of("string", "object", "array").contains(field.getType()))
                failField(path, Messages.get("error.application_core.model.definition.model_parameter_validator.33"));
            if (role != null
                    && !timedMedia
                    && (field.getMinDurationSeconds() != null
                            || field.getMaxDurationSeconds() != null
                            || field.getMaxTotalDurationSeconds() != null))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.34"));
            for (BigDecimal bound : new BigDecimal[] {
                field.getMinDurationSeconds(),
                field.getMaxDurationSeconds(),
                field.getMaxTotalDurationSeconds(),
                field.getMaxFileSizeMb()
            })
                if (bound != null && (role == null || bound.signum() < 0))
                    failField(
                            path, Messages.get("error.application_core.model.definition.model_parameter_validator.35"));
            if (field.getMinDurationSeconds() != null
                    && field.getMaxDurationSeconds() != null
                    && field.getMinDurationSeconds().compareTo(field.getMaxDurationSeconds()) > 0)
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.36"));
            if (field.getMaxFileSizeBytes() != null) {
                if (role == null)
                    failField(
                            path, Messages.get("error.application_core.model.definition.model_parameter_validator.37"));
                if (field.getMaxFileSizeBytes() <= 0)
                    failField(
                            path, Messages.get("error.application_core.model.definition.model_parameter_validator.38"));
            }
            if (field.getClipDurationSeconds() != null
                    && (!timedMedia || field.getClipDurationSeconds().signum() <= 0))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.39"));
            if (field.getFormats() != null && !field.getFormats().isEmpty()) {
                if (role == null)
                    failField(
                            path, Messages.get("error.application_core.model.definition.model_parameter_validator.40"));
                if (field.getFormats().stream().anyMatch(format -> format == null || !format.matches("[A-Za-z0-9]+")))
                    failField(
                            path, Messages.get("error.application_core.model.definition.model_parameter_validator.41"));
            }
            if ((field.getMinimum() != null || field.getMaximum() != null)
                    && Set.of("boolean", "object").contains(field.getType()))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.42"));
            if (field.getStep() != null && !Set.of("number", "integer").contains(field.getType()))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.43"));
            if (Set.of("integer", "string", "array").contains(field.getType())) {
                for (BigDecimal bound : new BigDecimal[] {field.getMinimum(), field.getMaximum(), field.getStep()})
                    if (bound != null && bound.stripTrailingZeros().scale() > 0)
                        fail(Messages.get("error.application_core.model.definition.model_parameter_validator.44"));
            }
            if (Set.of("string", "array").contains(field.getType())
                    && field.getMinimum() != null
                    && field.getMinimum().signum() < 0)
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.45"));
            if ("object".equals(field.getType())) validateFields(field.getProperties(), path + ".", paths, depth + 1);
            if ("array".equals(field.getType())) {
                if (field.getItems() == null)
                    fail(Messages.get("error.application_core.model.definition.model_parameter_validator.46"));
                validateFields(List.of(field.getItems()), "", new HashSet<>(), depth + 1);
            }
            if (field.getDefaultValue() != null) checkValue(field, field.getDefaultValue(), path);
        }
    }

    private static boolean reserved(String name, int depth) {
        return RESERVED.contains(name)
                && (depth == 0
                        || Set.of("__proto__", "prototype", "constructor", "apiKey", "apiSecret", "authorization")
                                .contains(name));
    }

    public static void normalize(ModelCapabilityDefinition definition, Map<String, Object> parameters) {
        normalize(definition, parameters, false);
    }

    public static ModelCapabilityDefinition withDeferredPrompt(ModelCapabilityDefinition definition) {
        ModelCapabilityDefinition partial =
                JSON.parseObject(JSON.toJSONString(definition), ModelCapabilityDefinition.class);
        partial.setParameters(safe(partial.getParameters()).stream()
                .filter(field -> !"prompt".equals(field.getName()))
                .toList());
        partial.setRules(safe(partial.getRules()).stream()
                .filter(rule -> rule.getConditions().stream().noneMatch(ModelParameterValidator::usesPrompt))
                .peek(rule -> rule.setActions(rule.getActions().stream()
                        .filter(action -> !"prompt".equals(action.getField()))
                        .toList()))
                .filter(rule -> !rule.getActions().isEmpty())
                .toList());
        return partial;
    }

    public static Map<String, Object> preview(ModelCapabilityDefinition definition, Map<String, Object> parameters) {
        if (definition == null) {
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.1"));
        }
        validateDefinition(definition);
        Map<String, Object> requested =
                parameters == null ? new LinkedHashMap<>() : JSON.parseObject(JSON.toJSONString(parameters));
        ModelCapabilityDefinition effective =
                JSON.parseObject(JSON.toJSONString(definition), ModelCapabilityDefinition.class);
        Map<String, Object> probe = JSON.parseObject(JSON.toJSONString(requested));
        applyDefaults(effective.getParameters(), probe);
        for (String path : forbiddenFields(effective.getRules(), probe)) {
            clearDefault(effective.getParameters(), path);
        }
        normalize(effective, requested);
        return requested;
    }

    public static void validateRules(ModelCapabilityDefinition definition, Map<String, Object> values) {
        if (definition == null || values == null) return;
        for (ModelParameterRule rule : safe(definition.getRules())) {
            if (knownRuleTruth(rule, values) != KnownTruth.TRUE) continue;
            for (ModelParameterRule.Action action : safe(rule.getActions())) {
                validateKnownAction(action, values);
            }
        }
    }

    private static Set<String> forbiddenFields(List<ModelParameterRule> rules, Map<String, Object> values) {
        Set<String> forbidden = new HashSet<>();
        for (ModelParameterRule rule : safe(rules)) {
            boolean applies = "any".equals(rule.getMatch())
                    ? rule.getConditions().stream().anyMatch(condition -> matches(condition, values))
                    : rule.getConditions().stream().allMatch(condition -> matches(condition, values));
            if (!applies) continue;
            for (ModelParameterRule.Action action : safe(rule.getActions())) {
                if ("forbidden".equals(action.getOperator())) forbidden.add(action.getField());
            }
        }
        return forbidden;
    }

    private static void clearDefault(List<ModelParameter> fields, String path) {
        if (fields == null) return;
        int separator = path.indexOf('.');
        String name = separator < 0 ? path : path.substring(0, separator);
        String nestedPath = separator < 0 ? null : path.substring(separator + 1);
        for (ModelParameter field : fields) {
            if (!Objects.equals(field.getName(), name)) continue;
            if (nestedPath == null) field.setDefaultValue(null);
            else clearDefault(field.getProperties(), nestedPath);
            return;
        }
    }

    private static boolean usesPrompt(ModelParameterRule.Condition condition) {
        return "prompt".equals(condition.getField())
                || safe(condition.getConditions()).stream().anyMatch(ModelParameterValidator::usesPrompt);
    }

    public static void normalize(
            ModelCapabilityDefinition definition, Map<String, Object> parameters, boolean metadataPending) {
        if (definition == null) return;
        Map<String, Object> requestedValues = JSON.parseObject(JSON.toJSONString(parameters));
        applyDefaults(definition.getParameters(), parameters);
        Map<String, Object> fixed = new LinkedHashMap<>();
        List<ModelParameterRule.Action> actions = new ArrayList<>();
        for (ModelParameterRule rule : safe(definition.getRules())) {
            if (metadataPending && ModelMaterialStatistics.usesStatistics(rule)) continue;
            boolean applies = "any".equals(rule.getMatch())
                    ? rule.getConditions().stream().anyMatch(c -> matches(c, parameters))
                    : rule.getConditions().stream().allMatch(c -> matches(c, parameters));
            if (applies) actions.addAll(rule.getActions());
        }
        for (ModelParameterRule.Action action : actions) {
            if (!"fixed".equals(action.getOperator())) continue;
            if (fixed.containsKey(action.getField()) && !same(fixed.get(action.getField()), action.getValue()))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.16"));
            fixed.put(action.getField(), action.getValue());
            Object requested = read(requestedValues, action.getField());
            if (requested != null && !same(requested, action.getValue()))
                failField(
                        action.getField(),
                        Messages.get("error.application_core.model.definition.model_parameter_validator.24"));
            write(parameters, action.getField(), action.getValue());
        }
        for (ModelParameterRule.Action action : actions) {
            Object value = read(parameters, action.getField());
            switch (action.getOperator()) {
                case "required" -> {
                    if (empty(value))
                        failField(
                                action.getField(),
                                Messages.get("error.application_core.model.definition.model_parameter_validator.47"));
                }
                case "forbidden" -> {
                    if (!empty(value))
                        failField(
                                action.getField(),
                                Messages.get("error.application_core.model.definition.model_parameter_validator.48"));
                }
                case "minimum" -> {
                    if (value != null && magnitude(value).compareTo(decimal(action.getValue())) < 0)
                        failField(action.getField(), minimumMessage(action.getValue()));
                }
                case "maximum" -> {
                    if (value != null && magnitude(value).compareTo(decimal(action.getValue())) > 0)
                        failField(action.getField(), maximumMessage(action.getValue()));
                }
                case "maximum_sum" -> {
                    Object other = read(parameters, action.getValueField());
                    if (other == null)
                        fail(Messages.get("error.application_core.model.definition.model_parameter_validator.49"));
                    if (value != null
                            && decimal(value).signum() >= 0
                            && decimal(value).add(decimal(other)).compareTo(decimal(action.getValue())) > 0)
                        failField(
                                action.getField(),
                                Messages.get(
                                        "error.application_core.model.definition.model_parameter_validator.50",
                                        displayConstraint(action.getValue())));
                }
                case "choices" -> {
                    if (value != null && !allowed(value, (List<?>) action.getValue()))
                        failField(action.getField(), choicesMessage((List<?>) action.getValue()));
                }
                default -> {}
            }
        }
        checkFields(definition.getParameters(), parameters, "");
    }

    private static boolean matches(ModelParameterRule.Condition c, Map<String, Object> parameters) {
        if (c.getMatch() != null)
            return "any".equals(c.getMatch())
                    ? c.getConditions().stream().anyMatch(child -> matches(child, parameters))
                    : c.getConditions().stream().allMatch(child -> matches(child, parameters));
        Object value = read(parameters, c.getField());
        String op = c.getOperator();
        return switch (op) {
            case "present" -> !empty(value);
            case "absent" -> empty(value);
            case "eq" -> same(value, c.getValue());
            case "neq" -> !same(value, c.getValue());
            case "in" -> c.getValue() instanceof List<?> list && list.stream().anyMatch(v -> same(value, v));
            default -> {
                if (value == null) yield false;
                int comparison =
                        (op.startsWith("count_") ? magnitude(value) : decimal(value)).compareTo(decimal(c.getValue()));
                yield switch (op.replace("count_", "")) {
                    case "gt" -> comparison > 0;
                    case "gte" -> comparison >= 0;
                    case "lt" -> comparison < 0;
                    case "lte" -> comparison <= 0;
                    default -> false;
                };
            }
        };
    }

    private enum KnownTruth {
        TRUE,
        FALSE,
        UNKNOWN
    }

    private static KnownTruth knownRuleTruth(ModelParameterRule rule, Map<String, Object> values) {
        return knownConditionsTruth(rule.getMatch(), rule.getConditions(), values);
    }

    private static KnownTruth knownConditionTruth(ModelParameterRule.Condition condition, Map<String, Object> values) {
        if (condition.getMatch() != null) {
            return knownConditionsTruth(condition.getMatch(), condition.getConditions(), values);
        }
        if (!knownPath(values, condition.getField())) return KnownTruth.UNKNOWN;
        return matches(condition, values) ? KnownTruth.TRUE : KnownTruth.FALSE;
    }

    private static KnownTruth knownConditionsTruth(
            String match, List<ModelParameterRule.Condition> conditions, Map<String, Object> values) {
        boolean any = "any".equals(match);
        boolean unknown = false;
        for (ModelParameterRule.Condition condition : safe(conditions)) {
            KnownTruth result = knownConditionTruth(condition, values);
            if (any && result == KnownTruth.TRUE) return KnownTruth.TRUE;
            if (!any && result == KnownTruth.FALSE) return KnownTruth.FALSE;
            if (result == KnownTruth.UNKNOWN) unknown = true;
        }
        if (unknown) return KnownTruth.UNKNOWN;
        return any ? KnownTruth.FALSE : KnownTruth.TRUE;
    }

    private static void validateKnownAction(ModelParameterRule.Action action, Map<String, Object> values) {
        String field = action.getField();
        if (!knownPath(values, field)) {
            // A triggered `required` rule must fail for an absent field, not skip validation.
            if ("required".equals(action.getOperator()))
                failField(field, Messages.get("error.application_core.model.definition.model_parameter_validator.47"));
            return;
        }
        Object value = read(values, field);
        switch (action.getOperator()) {
            case "required" -> {
                if (empty(value))
                    failField(
                            field,
                            Messages.get("error.application_core.model.definition.model_parameter_validator.47"));
            }
            case "forbidden" -> {
                if (!empty(value))
                    failField(
                            field,
                            Messages.get("error.application_core.model.definition.model_parameter_validator.48"));
            }
            case "minimum" -> {
                if (value != null && magnitude(value).compareTo(decimal(action.getValue())) < 0)
                    failField(field, minimumMessage(action.getValue()));
            }
            case "maximum" -> {
                if (value != null && magnitude(value).compareTo(decimal(action.getValue())) > 0)
                    failField(field, maximumMessage(action.getValue()));
            }
            case "maximum_sum" -> {
                if (!knownPath(values, action.getValueField())) return;
                Object other = read(values, action.getValueField());
                if (value != null
                        && other != null
                        && decimal(value).signum() >= 0
                        && decimal(value).add(decimal(other)).compareTo(decimal(action.getValue())) > 0) {
                    failField(
                            field,
                            Messages.get(
                                    "error.application_core.model.definition.model_parameter_validator.50",
                                    displayConstraint(action.getValue())));
                }
            }
            case "choices" -> {
                if (value != null && !allowed(value, (List<?>) action.getValue()))
                    failField(field, choicesMessage((List<?>) action.getValue()));
            }
            default -> {}
        }
    }

    private static boolean knownPath(Map<String, Object> values, String path) {
        Object current = values;
        for (String part : path.split("\\.")) {
            if (current == null) return true;
            if (!(current instanceof Map<?, ?> map) || !map.containsKey(part)) return false;
            current = map.get(part);
        }
        return true;
    }

    @SuppressWarnings("unchecked")
    private static void applyDefaults(List<ModelParameter> fields, Map<String, Object> data) {
        for (ModelParameter field : safe(fields)) {
            if (data.get(field.getName()) == null && field.getDefaultValue() != null)
                data.put(field.getName(), JSON.parse(JSON.toJSONString(field.getDefaultValue())));
            Object value = data.get(field.getName());
            if (value instanceof Map<?, ?> map && "object".equals(field.getType()))
                applyDefaults(field.getProperties(), (Map<String, Object>) map);
            if (value instanceof List<?> list && "array".equals(field.getType()) && field.getItems() != null)
                for (Object item : list) applyItemDefaults(field.getItems(), item);
        }
    }

    @SuppressWarnings("unchecked")
    private static void applyItemDefaults(ModelParameter schema, Object value) {
        if (value instanceof Map<?, ?> map && "object".equals(schema.getType()))
            applyDefaults(schema.getProperties(), (Map<String, Object>) map);
        if (value instanceof List<?> list && "array".equals(schema.getType()) && schema.getItems() != null)
            for (Object item : list) applyItemDefaults(schema.getItems(), item);
    }

    private static void checkFields(List<ModelParameter> fields, Map<?, ?> data, String prefix) {
        for (ModelParameter field : safe(fields)) {
            Object value = data.get(field.getName());
            String path = prefix + field.getName();
            if (Boolean.TRUE.equals(field.getRequired()) && empty(value))
                failField(path, Messages.get("error.application_core.model.definition.model_parameter_validator.47"));
            if (value != null) checkValue(field, value, path);
        }
    }

    private static void checkValue(ModelParameter field, Object value, String path) {
        if (field.getAlternatives() != null && !field.getAlternatives().isEmpty()) {
            for (var alternative : field.getAlternatives())
                try {
                    checkValue(alternative, value, path);
                    return;
                } catch (ServiceException incompatible) {
                }
            failField(path, Messages.get("error.application_core.model.definition.model_parameter_validator.51"));
        }
        boolean valid = switch (field.getType()) {
            case "string" -> value instanceof String;
            case "number" -> value instanceof Number;
            case "integer" ->
                value instanceof Number && decimal(value).stripTrailingZeros().scale() <= 0;
            case "boolean" -> value instanceof Boolean;
            case "object" -> value instanceof Map<?, ?>;
            case "array" -> value instanceof List<?>;
            default -> false;
        };
        if (!valid)
            failField(
                    path,
                    Messages.get(
                            "error.application_core.model.definition.model_parameter_validator.52",
                            typeLabel(field.getType())));
        if ("footnote".equals(field.getName())
                && value instanceof String text
                && text.codePointCount(0, text.length()) > 16)
            failField(path, Messages.get("error.application_core.model.definition.model_parameter_validator.57"));
        boolean customSizeAllowed = "size".equals(field.getName())
                && allowsCustomSize(field)
                && value instanceof String text
                && text.trim().matches("\\d+\\s*[x×*]\\s*\\d+");
        if (field.getChoices() != null
                && !field.getChoices().isEmpty()
                && !allowed(value, field.getChoices())
                && !customSizeAllowed) failField(path, choicesMessage(field.getChoices()));
        if (field.getMinimum() != null && magnitude(value).compareTo(field.getMinimum()) < 0)
            failField(path, minimumMessage(field.getMinimum()));
        if (field.getMaximum() != null && magnitude(value).compareTo(field.getMaximum()) > 0)
            failField(path, maximumMessage(field.getMaximum()));
        if (field.getStep() != null
                && value instanceof Number
                && decimal(value)
                                .subtract(field.getMinimum() == null ? BigDecimal.ZERO : field.getMinimum())
                                .remainder(field.getStep())
                                .signum()
                        != 0)
            failField(
                    path,
                    Messages.get(
                            "error.application_core.model.definition.model_parameter_validator.53",
                            displayConstraint(field.getStep())));
        if (value instanceof Map<?, ?> map && "object".equals(field.getType()))
            checkFields(field.getProperties(), map, path + ".");
        if (value instanceof List<?> list && field.getItems() != null) {
            for (int i = 0; i < list.size(); i++) {
                if (list.get(i) == null)
                    failField(
                            path, Messages.get("error.application_core.model.definition.model_parameter_validator.54"));
                checkValue(field.getItems(), list.get(i), path + "[" + i + "]");
            }
        }
    }

    public static Object read(Map<String, Object> data, String path) {
        Object current = data;
        for (String part : path.split("\\.")) current = current instanceof Map<?, ?> map ? map.get(part) : null;
        return current;
    }

    @SuppressWarnings("unchecked")
    public static void write(Map<String, Object> data, String path, Object value) {
        String[] parts = path.split("\\.");
        Map<String, Object> current = data;
        for (int i = 0; i < parts.length - 1; i++) {
            Object nested = current.get(parts[i]);
            if (nested == null) {
                nested = new LinkedHashMap<String, Object>();
                current.put(parts[i], nested);
            }
            if (!(nested instanceof Map<?, ?>))
                fail(Messages.get("error.application_core.model.definition.model_parameter_validator.55"));
            current = (Map<String, Object>) nested;
        }
        current.put(parts[parts.length - 1], value);
    }

    private static boolean empty(Object value) {
        return value == null || value instanceof String s && s.isBlank() || value instanceof List<?> l && l.isEmpty();
    }

    private static boolean same(Object a, Object b) {
        if (a instanceof Number && b instanceof Number) return decimal(a).compareTo(decimal(b)) == 0;
        if (a instanceof Map<?, ?> left && b instanceof Map<?, ?> right)
            return left.keySet().equals(right.keySet())
                    && left.keySet().stream().allMatch(key -> same(left.get(key), right.get(key)));
        if (a instanceof List<?> left && b instanceof List<?> right) {
            if (left.size() != right.size()) return false;
            for (int i = 0; i < left.size(); i++) if (!same(left.get(i), right.get(i))) return false;
            return true;
        }
        return Objects.equals(a, b);
    }

    private static boolean allowed(Object value, List<?> choices) {
        return value instanceof List<?> list
                ? list.stream().allMatch(item -> choices.stream().anyMatch(choice -> choiceMatches(choice, item)))
                : choices.stream().anyMatch(choice -> choiceMatches(choice, value));
    }

    private static boolean choiceMatches(Object choice, Object value) {
        Object normalized = choiceValue(choice);
        if (normalized instanceof Boolean || value instanceof Boolean) {
            String left = String.valueOf(normalized).trim();
            String right = String.valueOf(value).trim();
            return ("true".equalsIgnoreCase(left) || "false".equalsIgnoreCase(left))
                    && ("true".equalsIgnoreCase(right) || "false".equalsIgnoreCase(right))
                    && left.equalsIgnoreCase(right);
        }
        return same(normalized, value);
    }

    /** Structured presentation choices may carry an explicit label next to the wire value. */
    private static Object choiceValue(Object choice) {
        if (choice instanceof Map<?, ?> map && map.containsKey("value")) return map.get("value");
        return choice;
    }

    private static BigDecimal magnitude(Object value) {
        return value instanceof List<?> list
                ? BigDecimal.valueOf(list.size())
                : value instanceof String s ? BigDecimal.valueOf(s.length()) : decimal(value);
    }

    private static BigDecimal decimal(Object value) {
        try {
            return new BigDecimal(String.valueOf(value));
        } catch (RuntimeException ex) {
            fail(Messages.get("error.application_core.model.definition.model_parameter_validator.56"));
            return BigDecimal.ZERO;
        }
    }

    private static String minimumMessage(Object minimum) {
        return "参数低于允许下限，最小值为 " + displayConstraint(minimum);
    }

    private static String maximumMessage(Object maximum) {
        return "参数超过允许上限，最大值为 " + displayConstraint(maximum);
    }

    private static String displayConstraint(Object value) {
        if (value instanceof BigDecimal number)
            return number.stripTrailingZeros().toPlainString();
        if (value instanceof Number)
            return new BigDecimal(String.valueOf(value)).stripTrailingZeros().toPlainString();
        return String.valueOf(value);
    }

    private static String choicesMessage(List<?> choices) {
        List<String> values = safe(choices).stream()
                .limit(20)
                .map(ModelParameterValidator::displayChoice)
                .filter(Objects::nonNull)
                .toList();
        if (values.size() != choices.size()) return "参数值无效，请从模型能力允许值中选择";
        String joined = String.join("、", values);
        return joined.length() <= 300 ? "参数值无效，允许值为：" + joined : "参数值无效，请从模型能力允许值中选择";
    }

    private static String displayChoice(Object value) {
        if (value instanceof Map<?, ?> map) {
            Object label = map.get("label");
            if (label instanceof String text && !text.isBlank() && text.matches("[\\p{L}\\p{N}_.:+/\\- ]{1,64}"))
                return text.trim();
            return displayChoice(map.get("value"));
        }
        if (value instanceof Number || value instanceof Boolean) return displayConstraint(value);
        if (value instanceof String text && text.matches("[\\p{L}\\p{N}_.:+/\\-]{1,64}")) return text;
        return null;
    }

    private static String typeLabel(String type) {
        return switch (type) {
            case "string" -> "文本";
            case "number" -> "数字";
            case "integer" -> "整数";
            case "boolean" -> "布尔值";
            case "object" -> "对象";
            case "array" -> "列表";
            default -> "已声明类型";
        };
    }

    private static <T> List<T> safe(List<T> list) {
        return list == null ? List.of() : list;
    }

    private static void failField(String field, String message) {
        log.info(Messages.get("log.application_core.model.definition.model_parameter_validator.1", field, message));
        throw new ServiceException(field + "：" + message, 400)
                .setDetailMessage(MediaPreparationErrorCode.MODEL_PARAMETERS_INVALID.name());
    }

    private static void fail(String message) {
        log.info(Messages.get("log.application_core.model.definition.model_parameter_validator.2", message));
        throw new ServiceException(message).setDetailMessage(MediaPreparationErrorCode.MODEL_CAPABILITY_INVALID.name());
    }
}
