package com.righthand.runtime.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.AvailableModelView;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionRepository;
import com.righthand.skill.service.SkillLifecycleService;
import com.righthand.skill.service.SkillLifecycleViews;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class RuntimeCatalogService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final String GROUP_SKILLS = "skills";
    private static final String GROUP_AGENTS = "agents";

    private final SkillLifecycleService skillLifecycleService;
    private final RuntimeAgentRepository agentRepository;
    private final RuntimeAgentVersionRepository versionRepository;
    private final ModelCatalogService modelCatalogService;
    private final ObjectMapper objectMapper;

    public RuntimeCatalogService(
            SkillLifecycleService skillLifecycleService,
            RuntimeAgentRepository agentRepository,
            RuntimeAgentVersionRepository versionRepository,
            ModelCatalogService modelCatalogService,
            ObjectMapper objectMapper) {
        this.skillLifecycleService = skillLifecycleService;
        this.agentRepository = agentRepository;
        this.versionRepository = versionRepository;
        this.modelCatalogService = modelCatalogService;
        this.objectMapper = objectMapper;
    }

    @Transactional(readOnly = true)
    public PageResult<RuntimeViews.RuntimeCatalogGroupView> listGroups(
            int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        List<RuntimeViews.RuntimeCatalogGroupView> groups = List.of(
                new RuntimeViews.RuntimeCatalogGroupView(
                        GROUP_SKILLS, "Skills", "Callable published skills.",
                        skillMembers(actor).size()),
                new RuntimeViews.RuntimeCatalogGroupView(
                        GROUP_AGENTS, "Runtime Agents", "Callable runtime agents.",
                        agentMembers(actor).size()));
        int from = Math.min(groups.size(), page * size);
        int to = Math.min(groups.size(), from + size);
        return new PageResult<>(groups.subList(from, to), page, size, groups.size());
    }

    @Transactional(readOnly = true)
    public PageResult<RuntimeViews.RuntimeCatalogMemberView> listMembers(
            String groupCode, int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        List<RuntimeViews.RuntimeCatalogMemberView> members = switch (normalizeGroup(groupCode)) {
            case GROUP_SKILLS -> skillMembers(actor);
            case GROUP_AGENTS -> agentMembers(actor);
            default -> throw groupNotFound();
        };
        int from = Math.min(members.size(), page * size);
        int to = Math.min(members.size(), from + size);
        return new PageResult<>(members.subList(from, to), page, size, members.size());
    }

    @Transactional(readOnly = true)
    public PageResult<RuntimeViews.RuntimeCatalogModelView> listModels(
            String groupCode, int page, int size, LocalPrincipal actor) {
        validatePage(page, size);
        List<RuntimeViews.RuntimeCatalogMemberView> members = switch (normalizeGroup(groupCode)) {
            case GROUP_SKILLS -> skillMembers(actor);
            case GROUP_AGENTS -> agentMembers(actor);
            default -> throw groupNotFound();
        };
        Map<String, List<String>> modelMembers = new LinkedHashMap<>();
        for (RuntimeViews.RuntimeCatalogMemberView member : members) {
            for (String modelCode : member.models()) {
                modelMembers.computeIfAbsent(modelCode, ignored -> new ArrayList<>()).add(member.memberCode());
            }
        }
        Map<String, AvailableModelView> modelsByCode = new LinkedHashMap<>();
        for (AvailableModelView model : modelCatalogService.listAvailableModels("TEXT", 0, 100).items()) {
            modelsByCode.put(model.modelCode(), model);
        }
        List<RuntimeViews.RuntimeCatalogModelView> models = new ArrayList<>();
        for (Map.Entry<String, List<String>> entry : modelMembers.entrySet()) {
            AvailableModelView model = modelsByCode.get(entry.getKey());
            models.add(new RuntimeViews.RuntimeCatalogModelView(
                    entry.getKey(),
                    model == null ? entry.getKey() : model.displayName(),
                    model == null ? "TEXT" : model.capability(),
                    model == null ? BigDecimal.ZERO : model.unitCost(),
                    entry.getValue()));
        }
        int from = Math.min(models.size(), page * size);
        int to = Math.min(models.size(), from + size);
        return new PageResult<>(models.subList(from, to), page, size, models.size());
    }

    private List<RuntimeViews.RuntimeCatalogMemberView> skillMembers(LocalPrincipal actor) {
        List<RuntimeViews.RuntimeCatalogMemberView> members = new ArrayList<>();
        for (SkillLifecycleViews.SkillOptionView option : skillLifecycleService.listSkillOptions()) {
            if (!"PUBLISHED".equals(option.status()) || option.currentVersionId() == null) {
                continue;
            }
            SkillLifecycleViews.SkillAdminView skill = skillLifecycleService.getSkill(option.skillId());
            if (!"ENTRYPOINT".equals(skill.invocationScope())) {
                continue;
            }
            if (!"PUBLIC".equals(skill.visibility())
                    && skill.ownerUserId() != null
                    && skill.ownerUserId() != actor.id()
                    && !actor.isAdmin()) {
                continue;
            }
            SkillLifecycleViews.SkillVersionDetailView current = skill.versions().stream()
                    .filter(SkillLifecycleViews.SkillVersionDetailView::current)
                    .findFirst()
                    .orElse(null);
            if (current == null) {
                continue;
            }
            List<String> models = skillModels(current.manifestJson());
            members.add(new RuntimeViews.RuntimeCatalogMemberView(
                    "SKILL", skill.id(), skill.code(), skill.name(), skill.description(),
                    skill.iconUrl(), skill.visibility(), current.id(), current.version(),
                    models.isEmpty() ? null : models.getFirst(), models));
        }
        return members;
    }

    private List<RuntimeViews.RuntimeCatalogMemberView> agentMembers(LocalPrincipal actor) {
        List<RuntimeViews.RuntimeCatalogMemberView> members = new ArrayList<>();
        for (RuntimeAgentEntity agent : agentRepository.findAll()) {
            if (agent.getDeletedAt() != null || !"ACTIVE".equals(agent.getStatus())
                    || agent.getCurrentVersionId() == null) {
                continue;
            }
            if (!"PUBLIC".equals(agent.getVisibility())
                    && agent.getOwnerUserId() != actor.id()
                    && !actor.isAdmin()) {
                continue;
            }
            RuntimeAgentVersionEntity version = versionRepository
                    .findById(agent.getCurrentVersionId()).orElse(null);
            if (version == null) {
                continue;
            }
            JsonNode payload = readTree(version.getPayloadJson());
            String defaultModelCode = payload == null ? null : text(payload, "defaultModelCode");
            List<String> models = payload == null ? List.of() : stringList(payload, "selectableModelCodes");
            members.add(new RuntimeViews.RuntimeCatalogMemberView(
                    "AGENT", agent.getId(), agent.getAgentCode(), agent.getName(),
                    agent.getDescription(), agent.getIconUrl(), agent.getVisibility(),
                    version.getId(), version.getVersion(), defaultModelCode, models));
        }
        return members;
    }

    private List<String> skillModels(String manifestJson) {
        JsonNode root = readTree(manifestJson);
        if (root == null) {
            return List.of();
        }
        Set<String> models = new LinkedHashSet<>();
        String defaultModelCode = text(root, "defaultModelCode");
        if (defaultModelCode != null) {
            models.add(defaultModelCode);
        }
        models.addAll(stringList(root, "selectableModelCodes"));
        return List.copyOf(models);
    }

    private JsonNode readTree(String value) {
        if (value == null) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored runtime catalog payload is not valid JSON.", exception);
        }
    }

    private static String text(JsonNode node, String field) {
        JsonNode value = node.get(field);
        return value != null && value.isString() ? value.stringValue() : null;
    }

    private static List<String> stringList(JsonNode node, String field) {
        JsonNode value = node.get(field);
        if (value == null || !value.isArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode item : value) {
            if (item.isString()) {
                result.add(item.stringValue());
            }
        }
        return result;
    }

    private static String normalizeGroup(String groupCode) {
        if (groupCode == null) {
            throw new ValidationException("RUNTIME_CATALOG_GROUP_REQUIRED", "groupCode is required.");
        }
        return groupCode.trim().toLowerCase();
    }

    private static NotFoundException groupNotFound() {
        return new NotFoundException(
                "RUNTIME_CATALOG_GROUP_NOT_FOUND", "Runtime catalog group was not found.");
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException(
                    "INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }
}
