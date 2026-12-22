package cn.tolim.righthand.application.core.model.definition;

import cn.tolim.righthand.application.core.platform.domain.RightHandConfig;
import cn.tolim.righthand.application.core.platform.domain.model.ModelCapabilityDefinition;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameter;
import cn.tolim.righthand.application.core.platform.domain.model.ModelParameterRule;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import java.util.ArrayList;
import java.util.Collection;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.Data;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class ModelCapabilityOverrideService {
    public static final String CONFIG_CATEGORY = "model_capability_override";

    private final IRightHandConfigService configService;
    private final ObjectMapper objectMapper;

    public record PreparedOverride(String routeKey, String json, boolean empty) {}

    public void applyAll(Map<String, List<ModelCapabilityDefinition>> definitionsByRoute) {
        if (definitionsByRoute == null || definitionsByRoute.isEmpty()) return;
        Map<String, OverrideDocument> overrides = loadOverrides(definitionsByRoute.keySet());
        if (overrides.isEmpty()) return;
        for (Map.Entry<String, List<ModelCapabilityDefinition>> route : definitionsByRoute.entrySet()) {
            OverrideDocument document = overrides.get(normalize(route.getKey()));
            if (document == null || document.getCapabilities() == null || route.getValue() == null) continue;
            for (ModelCapabilityDefinition definition : route.getValue()) {
                CapabilityOverride override = document.getCapabilities().get(definition.getCode());
                if (override != null) apply(definition, override);
            }
        }
    }

    public PreparedOverride prepare(
            String routeKey,
            List<ModelCapabilityDefinition> heartDefinitions,
            List<ModelCapabilityDefinition> submittedDefinitions) {
        if (heartDefinitions == null || heartDefinitions.isEmpty()) {
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_definition_service.2"));
        }
        OverrideDocument document = derive(heartDefinitions, submittedDefinitions);
        try {
            String json = objectMapper.writeValueAsString(document);
            return new PreparedOverride(
                    normalize(routeKey), json, document.getCapabilities().isEmpty());
        } catch (JsonProcessingException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.model.definition.model_capability_override_service.2"));
        }
    }

    public void store(PreparedOverride prepared) {
        if (prepared == null) return;
        if (prepared.empty()) {
            String current = configService.getConfigValue(CONFIG_CATEGORY, prepared.routeKey());
            if (current == null || current.isBlank() || prepared.json().equals(current)) return;
        }
        configService.upsertConfigValue(CONFIG_CATEGORY, prepared.routeKey(), prepared.json());
        log.info(Messages.get(
                "log.application_core.model.definition.model_capability_override_service.1", prepared.routeKey()));
    }

    private Map<String, OverrideDocument> loadOverrides(Collection<String> routeKeys) {
        Set<String> keys = new LinkedHashSet<>();
        for (String routeKey : routeKeys) {
            if (routeKey != null && !routeKey.isBlank()) keys.add(normalize(routeKey));
        }
        if (keys.isEmpty()) return Map.of();
        List<RightHandConfig> rows = configService.list(Wrappers.<RightHandConfig>lambdaQuery()
                .eq(RightHandConfig::getCategory, CONFIG_CATEGORY)
                .eq(RightHandConfig::getDelFlag, "0")
                .in(RightHandConfig::getConfigName, keys)
                .orderByAsc(RightHandConfig::getId));
        Map<String, OverrideDocument> result = new LinkedHashMap<>();
        for (RightHandConfig row : rows) {
            if (row.getConfigName() == null
                    || row.getConfigValue() == null
                    || row.getConfigValue().isBlank()) continue;
            try {
                result.put(
                        normalize(row.getConfigName()),
                        objectMapper.readValue(row.getConfigValue(), OverrideDocument.class));
            } catch (JsonProcessingException error) {
                log.error(
                        Messages.get(
                                "log.application_core.model.definition.model_capability_override_service.2",
                                row.getConfigName()),
                        error);
                throw new ServiceException(Messages.get(
                        "error.application_core.model.definition.model_capability_override_service.3",
                        row.getConfigName()));
            }
        }
        return result;
    }

    private OverrideDocument derive(
            List<ModelCapabilityDefinition> heartDefinitions, List<ModelCapabilityDefinition> submittedDefinitions) {
        if (submittedDefinitions == null || submittedDefinitions.size() != heartDefinitions.size()) {
            throw heartOwned();
        }
        OverrideDocument document = new OverrideDocument();
        for (int index = 0; index < heartDefinitions.size(); index++) {
            ModelCapabilityDefinition raw = heartDefinitions.get(index);
            ModelCapabilityDefinition submitted = submittedDefinitions.get(index);
            if (raw == null || submitted == null || !nonOverridableShape(raw).equals(nonOverridableShape(submitted))) {
                throw heartOwned();
            }
            CapabilityOverride override = new CapabilityOverride();
            List<ModelParameter> rawParameters = raw.getParameters() == null ? List.of() : raw.getParameters();
            List<ModelParameter> submittedParameters = submitted.getParameters();
            if (submittedParameters == null || rawParameters.size() != submittedParameters.size()) {
                throw invalidParameterShape();
            }
            Map<String, ModelParameter> parameterOverrides = new LinkedHashMap<>();
            for (int parameterIndex = 0; parameterIndex < rawParameters.size(); parameterIndex++) {
                ModelParameter rawParameter = rawParameters.get(parameterIndex);
                ModelParameter submittedParameter = submittedParameters.get(parameterIndex);
                if (rawParameter == null
                        || submittedParameter == null
                        || !Objects.equals(rawParameter.getName(), submittedParameter.getName())) {
                    throw invalidParameterShape();
                }
                if (!objectMapper.valueToTree(rawParameter).equals(objectMapper.valueToTree(submittedParameter))) {
                    parameterOverrides.put(submittedParameter.getName(), submittedParameter);
                }
            }
            if (!parameterOverrides.isEmpty()) override.setParameters(parameterOverrides);
            List<ModelParameterRule> rawRules = raw.getRules() == null ? List.of() : raw.getRules();
            List<ModelParameterRule> submittedRules = submitted.getRules() == null ? List.of() : submitted.getRules();
            if (!objectMapper.valueToTree(rawRules).equals(objectMapper.valueToTree(submittedRules))) {
                override.setRules(submittedRules);
            }
            Map<String, Object> rawPresentation = raw.getPresentation() == null ? Map.of() : raw.getPresentation();
            Map<String, Object> submittedPresentation =
                    submitted.getPresentation() == null ? Map.of() : submitted.getPresentation();
            Map<String, Object> presentationPatch = presentationPatch(rawPresentation, submittedPresentation);
            if (!presentationPatch.isEmpty()) override.setPresentation(presentationPatch);
            if (override.getParameters() != null || override.getRules() != null || override.getPresentation() != null) {
                document.getCapabilities().put(raw.getCode(), override);
            }
        }
        return document;
    }

    private JsonNode nonOverridableShape(ModelCapabilityDefinition definition) {
        JsonNode node = objectMapper.valueToTree(definition);
        if (node instanceof ObjectNode object) {
            object.remove("parameters");
            object.remove("rules");
            object.remove("presentation");
        }
        return node;
    }

    private Map<String, Object> presentationPatch(
            Map<String, Object> heartPresentation, Map<String, Object> submittedPresentation) {
        Set<String> keys = new LinkedHashSet<>();
        keys.addAll(heartPresentation.keySet());
        keys.addAll(submittedPresentation.keySet());
        Map<String, Object> patch = new LinkedHashMap<>();
        for (String key : keys) {
            boolean heartHas = heartPresentation.containsKey(key);
            boolean submittedHas = submittedPresentation.containsKey(key);
            if (!heartHas && !submittedHas) continue;
            if (heartHas
                    && submittedHas
                    && objectMapper
                            .valueToTree(heartPresentation.get(key))
                            .equals(objectMapper.valueToTree(submittedPresentation.get(key)))) continue;
            patch.put(key, submittedHas ? submittedPresentation.get(key) : null);
        }
        return patch;
    }

    private void apply(ModelCapabilityDefinition definition, CapabilityOverride override) {
        if (override.getParameters() != null && definition.getParameters() != null) {
            List<ModelParameter> parameters =
                    new ArrayList<>(definition.getParameters().size());
            for (ModelParameter parameter : definition.getParameters()) {
                ModelParameter replacement = override.getParameters().get(parameter.getName());
                parameters.add(
                        replacement == null ? parameter : objectMapper.convertValue(replacement, ModelParameter.class));
            }
            definition.setParameters(parameters);
        }
        if (override.getRules() != null) {
            definition.setRules(
                    objectMapper.convertValue(override.getRules(), new TypeReference<List<ModelParameterRule>>() {}));
        }
        if (override.getPresentation() != null) {
            Map<String, Object> presentation = definition.getPresentation() == null
                    ? new LinkedHashMap<>()
                    : new LinkedHashMap<>(definition.getPresentation());
            override.getPresentation().forEach((key, value) -> {
                if (value == null) presentation.remove(key);
                else presentation.put(key, value);
            });
            definition.setPresentation(presentation);
        }
    }

    private ServiceException heartOwned() {
        return new ServiceException(Messages.get("error.application_core.model.definition.model_definition_service.6"));
    }

    private ServiceException invalidParameterShape() {
        return new ServiceException(
                Messages.get("error.application_core.model.definition.model_capability_override_service.1"));
    }

    private static String normalize(String value) {
        return value == null ? "" : value.trim().toLowerCase(Locale.ROOT);
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_EMPTY)
    static class OverrideDocument {
        private Map<String, CapabilityOverride> capabilities = new LinkedHashMap<>();
    }

    @Data
    @JsonIgnoreProperties(ignoreUnknown = true)
    @JsonInclude(JsonInclude.Include.NON_NULL)
    static class CapabilityOverride {
        private Map<String, ModelParameter> parameters;
        private List<ModelParameterRule> rules;

        @JsonInclude(value = JsonInclude.Include.NON_NULL, content = JsonInclude.Include.ALWAYS)
        private Map<String, Object> presentation;
    }
}
