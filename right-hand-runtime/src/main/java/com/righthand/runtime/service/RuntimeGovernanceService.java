package com.righthand.runtime.service;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeModelRetirementEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeModelRetirementRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeModuleBindingEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeModuleBindingRepository;
import com.righthand.skill.service.SkillLifecycleService;
import com.righthand.skill.service.SkillLifecycleViews;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class RuntimeGovernanceService {
    private final SkillLifecycleService skillLifecycleService;
    private final RuntimeAgentRepository agentRepository;
    private final RuntimeAgentVersionRepository versionRepository;
    private final RuntimeModuleBindingRepository moduleBindingRepository;
    private final RuntimeModelRetirementRepository modelRetirementRepository;
    private final ModelCatalogService modelCatalogService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RuntimeGovernanceService(
            SkillLifecycleService skillLifecycleService,
            RuntimeAgentRepository agentRepository,
            RuntimeAgentVersionRepository versionRepository,
            RuntimeModuleBindingRepository moduleBindingRepository,
            RuntimeModelRetirementRepository modelRetirementRepository,
            ModelCatalogService modelCatalogService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.skillLifecycleService = skillLifecycleService;
        this.agentRepository = agentRepository;
        this.versionRepository = versionRepository;
        this.moduleBindingRepository = moduleBindingRepository;
        this.modelRetirementRepository = modelRetirementRepository;
        this.modelCatalogService = modelCatalogService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeImpactView previewModelRetirement(String modelCode) {
        String normalizedCode = requireModelCode(modelCode);
        RuntimeModelRetirementEntity retirement =
                modelRetirementRepository.findByModelCode(normalizedCode).orElse(null);
        List<RuntimeViews.RuntimeImpactReference> references = modelReferences(normalizedCode);
        return new RuntimeViews.RuntimeImpactView(
                "MODEL", normalizedCode, references, references.size(),
                retirement != null, retirement == null ? null : retirement.getRetiredAt());
    }

    @Transactional
    public RuntimeViews.RuntimeRetireView retireModel(
            String modelCode, String reason, LocalPrincipal actor) {
        String normalizedCode = requireModelCode(modelCode);
        String normalizedReason = requireReason(reason);
        modelCatalogService.requireTextModel(normalizedCode);
        if (modelRetirementRepository.existsByModelCode(normalizedCode)) {
            throw new ConflictException(
                    "RUNTIME_MODEL_ALREADY_RETIRED", "The model is already retired for runtime use.");
        }
        List<RuntimeViews.RuntimeImpactReference> references = modelReferences(normalizedCode);
        Instant now = clock.instant();
        modelRetirementRepository.save(new RuntimeModelRetirementEntity(
                normalizedCode, normalizedReason, actor.id(), now));
        return new RuntimeViews.RuntimeRetireView(
                "MODEL", normalizedCode, true, now, references, references.size());
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeImpactView previewAgentRetirement(long agentId) {
        RuntimeAgentEntity agent = requireAgent(agentId);
        List<RuntimeViews.RuntimeImpactReference> references = agentReferences(agentId);
        boolean retired = agent.getDeletedAt() != null || "DISABLED".equals(agent.getStatus());
        return new RuntimeViews.RuntimeImpactView(
                "AGENT", agent.getAgentCode(), references, references.size(),
                retired, agent.getDeletedAt());
    }

    @Transactional
    public RuntimeViews.RuntimeRetireView retireAgent(
            long agentId, String reason, LocalPrincipal actor) {
        String normalizedReason = requireReason(reason);
        RuntimeAgentEntity agent = requireAgent(agentId);
        if (agent.getDeletedAt() != null || "DISABLED".equals(agent.getStatus())) {
            throw new ConflictException(
                    "RUNTIME_AGENT_ALREADY_RETIRED", "The runtime agent is already retired.");
        }
        List<RuntimeViews.RuntimeImpactReference> references = agentReferences(agentId);
        Instant now = clock.instant();
        for (RuntimeModuleBindingEntity binding :
                moduleBindingRepository.findByAgentIdOrderByModuleCodeAsc(agentId)) {
            binding.clear(actor.id(), now);
            moduleBindingRepository.save(binding);
        }
        agent.updateStatus("DISABLED", now);
        agentRepository.save(agent);
        return new RuntimeViews.RuntimeRetireView(
                "AGENT", agent.getAgentCode(), true, now, references, references.size());
    }

    private List<RuntimeViews.RuntimeImpactReference> modelReferences(String modelCode) {
        List<RuntimeViews.RuntimeImpactReference> references = new ArrayList<>();
        for (SkillLifecycleViews.SkillOptionView option : skillLifecycleService.listSkillOptions()) {
            SkillLifecycleViews.SkillAdminView skill = skillLifecycleService.getSkill(option.skillId());
            if (skill.currentVersionId() == null) {
                continue;
            }
            SkillLifecycleViews.SkillVersionDetailView current = skill.versions().stream()
                    .filter(SkillLifecycleViews.SkillVersionDetailView::current)
                    .findFirst().orElse(null);
            if (current == null || !manifestModels(current.manifestJson()).contains(modelCode)) {
                continue;
            }
            references.add(new RuntimeViews.RuntimeImpactReference(
                    "SKILL", skill.id(), skill.code(), skill.name(), current.id(), "current"));
        }
        for (RuntimeAgentEntity agent : agentRepository.findAll()) {
            if (agent.getDeletedAt() != null || agent.getCurrentVersionId() == null) {
                continue;
            }
            RuntimeAgentVersionEntity version = versionRepository
                    .findById(agent.getCurrentVersionId()).orElse(null);
            if (version == null || !payloadModels(version.getPayloadJson()).contains(modelCode)) {
                continue;
            }
            references.add(new RuntimeViews.RuntimeImpactReference(
                    "AGENT", agent.getId(), agent.getAgentCode(), agent.getName(),
                    version.getId(), "current"));
        }
        return references;
    }

    private List<RuntimeViews.RuntimeImpactReference> agentReferences(long agentId) {
        List<RuntimeViews.RuntimeImpactReference> references = new ArrayList<>();
        for (RuntimeModuleBindingEntity binding :
                moduleBindingRepository.findByAgentIdOrderByModuleCodeAsc(agentId)) {
            references.add(new RuntimeViews.RuntimeImpactReference(
                    "MODULE_BINDING", binding.getId(), binding.getModuleCode(), binding.getName(),
                    binding.getAgentVersionId(), "revision=" + binding.getRevision()));
        }
        return references;
    }

    private Set<String> manifestModels(String manifestJson) {
        JsonNode root = readTree(manifestJson);
        return modelCodes(root);
    }

    private Set<String> payloadModels(String payloadJson) {
        JsonNode root = readTree(payloadJson);
        return modelCodes(root);
    }

    private Set<String> modelCodes(JsonNode root) {
        Set<String> models = new HashSet<>();
        if (root == null) {
            return models;
        }
        JsonNode defaultModelCode = root.get("defaultModelCode");
        if (defaultModelCode != null && defaultModelCode.isString()) {
            models.add(defaultModelCode.stringValue());
        }
        JsonNode selectable = root.get("selectableModelCodes");
        if (selectable != null && selectable.isArray()) {
            for (JsonNode item : selectable) {
                if (item.isString()) {
                    models.add(item.stringValue());
                }
            }
        }
        return models;
    }

    private JsonNode readTree(String json) {
        try {
            return objectMapper.readTree(json);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored runtime payload is not valid JSON.", exception);
        }
    }

    private RuntimeAgentEntity requireAgent(long agentId) {
        return agentRepository.findById(agentId)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_NOT_FOUND", "Runtime agent was not found."));
    }

    private static String requireModelCode(String modelCode) {
        if (!StringUtils.hasText(modelCode) || modelCode.length() > 128) {
            throw new ValidationException(
                    "INVALID_MODEL_CODE", "modelCode is required and must not exceed 128 characters.");
        }
        return modelCode.trim();
    }

    private static String requireReason(String reason) {
        if (!StringUtils.hasText(reason) || reason.trim().length() > 500) {
            throw new ValidationException(
                    "RUNTIME_RETIRE_REASON_REQUIRED", "A retirement reason of up to 500 characters is required.");
        }
        return reason.trim();
    }
}
