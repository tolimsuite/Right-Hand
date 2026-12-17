package com.righthand.skill.service.skill;

import com.righthand.support.error.ValidationException;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Set;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

public final class SkillManifest {
    static final String DEFAULT_SYSTEM_PROMPT =
            "You are executing a published skill. Respond to the user's input and return only the result.";
    private static final String INVALID_MANIFEST_CODE = "INVALID_SKILL_MANIFEST";
    private static final int MAX_STEPS = 20;
    private static final int MAX_INPUT_NAME_LENGTH = 128;

    private final String systemPrompt;
    private final List<String> stepInstructions;
    private final List<RequiredInput> requiredInputs;

    private SkillManifest(String systemPrompt, List<String> stepInstructions, List<RequiredInput> requiredInputs) {
        this.systemPrompt = systemPrompt;
        this.stepInstructions = List.copyOf(stepInstructions);
        this.requiredInputs = List.copyOf(requiredInputs);
    }

    public static SkillManifest parse(ObjectMapper objectMapper, String manifestJson) {
        JsonNode root = readRoot(objectMapper, manifestJson);
        String instructions = readPromptField(root, "instructions");
        String legacySystemPrompt = readPromptField(root, "systemPrompt");
        String systemPrompt;
        if (StringUtils.hasText(instructions)) {
            systemPrompt = instructions;
        } else if (StringUtils.hasText(legacySystemPrompt)) {
            systemPrompt = legacySystemPrompt;
        } else {
            systemPrompt = DEFAULT_SYSTEM_PROMPT;
        }
        return new SkillManifest(systemPrompt, parseSteps(root), parseRequiredInputs(root));
    }

    public String systemPrompt() {
        return systemPrompt;
    }

    public List<String> stepInstructions() {
        return stepInstructions;
    }

    public boolean multiStep() {
        return !stepInstructions.isEmpty();
    }

    public List<String> missingInputs(Map<String, String> inputValues) {
        return requiredInputs.stream()
                .filter(RequiredInput::required)
                .map(RequiredInput::name)
                .filter(name -> !inputValues.containsKey(name))
                .toList();
    }

    private static JsonNode readRoot(ObjectMapper objectMapper, String manifestJson) {
        JsonNode root;
        try {
            root = objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(manifestJson);
        } catch (JacksonException exception) {
            throw invalid("Skill version manifest must be a JSON object.");
        }
        if (root == null || !root.isObject()) {
            throw invalid("Skill version manifest must be a JSON object.");
        }
        return root;
    }

    private static String readPromptField(JsonNode root, String fieldName) {
        JsonNode value = root.get(fieldName);
        if (value == null || value.isNull()) {
            return null;
        }
        if (!value.isString()) {
            throw invalid("Skill manifest field '" + fieldName + "' must be a string.");
        }
        return value.stringValue();
    }

    private static List<String> parseSteps(JsonNode root) {
        JsonNode stepsNode = root.get("steps");
        if (stepsNode == null || stepsNode.isNull()) {
            return List.of();
        }
        if (!stepsNode.isArray()) {
            throw invalid("Skill manifest field 'steps' must be an array.");
        }
        if (stepsNode.size() > MAX_STEPS) {
            throw invalid("Skill manifest field 'steps' must not exceed 20 entries.");
        }
        List<String> steps = new ArrayList<>();
        for (JsonNode stepNode : stepsNode) {
            String instruction;
            if (stepNode.isString()) {
                instruction = stepNode.stringValue();
            } else if (stepNode.isObject()) {
                JsonNode instructionNode = stepNode.get("instruction");
                if (instructionNode == null || !instructionNode.isString()) {
                    throw invalid("Each skill step must contain a string 'instruction'.");
                }
                instruction = instructionNode.stringValue();
            } else {
                throw invalid("Each skill step must be a string or an object with an 'instruction'.");
            }
            if (!StringUtils.hasText(instruction)) {
                throw invalid("Skill step instruction must not be blank.");
            }
            steps.add(instruction);
        }
        return steps;
    }

    private static List<RequiredInput> parseRequiredInputs(JsonNode root) {
        JsonNode inputsNode = root.get("requiredInputs");
        if (inputsNode == null || inputsNode.isNull()) {
            return List.of();
        }
        if (!inputsNode.isArray()) {
            throw invalid("Skill manifest field 'requiredInputs' must be an array.");
        }
        List<RequiredInput> inputs = new ArrayList<>();
        Set<String> names = new HashSet<>();
        for (JsonNode inputNode : inputsNode) {
            if (!inputNode.isObject()) {
                throw invalid("Each required input must be an object.");
            }
            JsonNode nameNode = inputNode.get("name");
            if (nameNode == null || !nameNode.isString() || !StringUtils.hasText(nameNode.stringValue())) {
                throw invalid("Each required input must have a non-blank string 'name'.");
            }
            String name = nameNode.stringValue().trim();
            if (name.length() > MAX_INPUT_NAME_LENGTH) {
                throw invalid("Skill input name must not exceed 128 characters.");
            }
            if (!names.add(name)) {
                throw invalid("Skill manifest contains duplicate input name '" + name + "'.");
            }
            String description = null;
            JsonNode descriptionNode = inputNode.get("description");
            if (descriptionNode != null && !descriptionNode.isNull()) {
                if (!descriptionNode.isString()) {
                    throw invalid("Skill input description must be a string.");
                }
                description = descriptionNode.stringValue();
            }
            boolean required = true;
            JsonNode requiredNode = inputNode.get("required");
            if (requiredNode != null && !requiredNode.isNull()) {
                if (!requiredNode.isBoolean()) {
                    throw invalid("Skill input field 'required' must be a boolean.");
                }
                required = requiredNode.booleanValue();
            }
            inputs.add(new RequiredInput(name, description, required));
        }
        return inputs;
    }

    private static ValidationException invalid(String message) {
        return new ValidationException(INVALID_MANIFEST_CODE, message);
    }

    record RequiredInput(String name, String description, boolean required) {
    }
}
