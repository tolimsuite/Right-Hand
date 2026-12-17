package com.righthand.skill.service.version;

import java.util.List;

public record SkillDraftPayload(
        String systemPrompt,
        String skillMarkdown,
        String inputSchemaJson,
        String outputSchemaJson,
        String defaultModelCode,
        List<String> selectableModelCodes,
        Integer maxOutputTokens,
        Integer contextWindowTokens,
        Integer safetyMarginTokens,
        String definitionJson,
        List<SkillDraftResource> resources,
        List<SkillDraftDependency> dependencies) {
    public SkillDraftPayload {
        selectableModelCodes = selectableModelCodes == null ? List.of() : List.copyOf(selectableModelCodes);
        resources = resources == null ? List.of() : List.copyOf(resources);
        dependencies = dependencies == null ? List.of() : List.copyOf(dependencies);
    }

    public record SkillDraftResource(String path, String contentType, String content) {
    }

    public record SkillDraftDependency(
            String relationKey, Long childSkillId, Long childVersionId, Boolean required) {
    }
}
