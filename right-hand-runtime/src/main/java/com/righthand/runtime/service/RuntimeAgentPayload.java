package com.righthand.runtime.service;

import java.util.List;

public record RuntimeAgentPayload(
        String mainMarkdown,
        String systemPrompt,
        String executorType,
        String protocolVersion,
        String modelCapabilityCode,
        String defaultModelCode,
        List<String> selectableModelCodes,
        Integer temperatureBasisPoints,
        Integer maxTurns,
        Integer maxToolCalls,
        String checkpointPolicy,
        String inputSchemaJson,
        String outputSchemaJson,
        String responsePolicyMode,
        Integer maxRepairAttempts,
        List<SkillBinding> skillBindings,
        List<ToolBinding> toolBindings,
        List<Resource> resources) {
    public RuntimeAgentPayload {
        selectableModelCodes = selectableModelCodes == null ? List.of() : List.copyOf(selectableModelCodes);
        skillBindings = skillBindings == null ? List.of() : List.copyOf(skillBindings);
        toolBindings = toolBindings == null ? List.of() : List.copyOf(toolBindings);
        resources = resources == null ? List.of() : List.copyOf(resources);
    }

    public record SkillBinding(Long skillId, Long skillVersionId) {
    }

    public record ToolBinding(String toolCode, String contractVersion, String schemaDigest) {
    }

    public record Resource(String path, String contentType, String content) {
    }
}
