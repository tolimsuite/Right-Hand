package com.righthand.runtime.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.AvailableModelView;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentDraftEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentDraftRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentSkillBindingEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentSkillBindingRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentToolBindingEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentToolBindingRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeAgentVersionRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeModelRetirementEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeModelRetirementRepository;
import com.righthand.runtime.infrastructure.persistence.RuntimeModuleBindingEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeModuleBindingRepository;
import com.righthand.skill.service.SkillDraftPayload;
import com.righthand.skill.service.SkillLifecycleService;
import com.righthand.skill.service.SkillLifecycleViews;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashSet;
import java.util.HexFormat;
import java.util.List;
import java.util.Objects;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Sort;
import org.springframework.data.jpa.domain.Specification;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.JsonNode;
import tools.jackson.databind.ObjectMapper;

@Service
public class RuntimeAgentAdminService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final Set<String> STATUSES = Set.of("ACTIVE", "DISABLED");
    private static final Set<String> VISIBILITIES = Set.of("PRIVATE", "PUBLIC");
    private static final Set<String> EXECUTOR_TYPES = Set.of("MODEL_PLAN", "SKILL_ORCHESTRATOR", "ASSISTANT_LOOP");
    private static final Set<String> CHECKPOINT_POLICIES = Set.of("TURN_BOUNDARY", "TOOL_BOUNDARY");
    private static final Set<String> RESPONSE_POLICY_MODES =
            Set.of("STRICT_LOCAL_JSON", "NATIVE_JSON_SCHEMA", "NATIVE_TOOL_STREAM", "");
    private static final String AGENT_CODE_PATTERN = "[a-z][a-z0-9._-]{1,63}";
    private static final String VERSION_PATTERN = "[0-9]+[.][0-9]+[.][0-9]+(?:[-+][A-Za-z0-9.-]+)?";
    private static final String RELATION_PATH_PATTERN = "references/[a-z0-9][a-z0-9._/-]{0,180}";
    private static final List<BuiltinSkill> BUILTIN_SKILLS = List.of(
            new BuiltinSkill(
                    "universal_canvas_skill",
                    "Universal Canvas Skill",
                    "Builtin skill for universal canvas agent workflows.",
                    "You are the builtin universal canvas skill. Follow the user request carefully."),
            new BuiltinSkill(
                    "story_script_skill",
                    "Story Script Skill",
                    "Builtin skill for screenwriter agent workflows.",
                    "You are the builtin story script skill. Write structured narrative responses."),
            new BuiltinSkill(
                    "spatial_previs_skill",
                    "Spatial Previs Skill",
                    "Builtin skill for spatial previs agent workflows.",
                    "You are the builtin spatial previs skill. Produce concise spatial planning output."));
    private static final List<RuntimeViews.RuntimeToolOptionView> TOOL_OPTIONS = List.of(
            new RuntimeViews.RuntimeToolOptionView(
                    "skill.invoke", "Invoke skill", "Invoke a bound skill version.", "1.0.0",
                    sha256Hex("skill.invoke:1.0.0")),
            new RuntimeViews.RuntimeToolOptionView(
                    "project.read", "Read project", "Read project metadata for the current context.", "1.0.0",
                    sha256Hex("project.read:1.0.0")),
            new RuntimeViews.RuntimeToolOptionView(
                    "asset.read", "Read asset", "Read asset metadata for the current context.", "1.0.0",
                    sha256Hex("asset.read:1.0.0")),
            new RuntimeViews.RuntimeToolOptionView(
                    "canvas.read", "Read canvas", "Read canvas nodes for the current context.", "1.0.0",
                    sha256Hex("canvas.read:1.0.0")),
            new RuntimeViews.RuntimeToolOptionView(
                    "canvas.write", "Write canvas", "Apply canvas mutations proposed by the agent.", "1.0.0",
                    sha256Hex("canvas.write:1.0.0")),
            new RuntimeViews.RuntimeToolOptionView(
                    "memory.search", "Search memory", "Search persisted assistant memory.", "1.0.0",
                    sha256Hex("memory.search:1.0.0")));

    private final RuntimeAgentRepository agentRepository;
    private final RuntimeAgentDraftRepository draftRepository;
    private final RuntimeAgentVersionRepository versionRepository;
    private final RuntimeAgentSkillBindingRepository skillBindingRepository;
    private final RuntimeAgentToolBindingRepository toolBindingRepository;
    private final RuntimeModuleBindingRepository moduleBindingRepository;
    private final RuntimeModelRetirementRepository modelRetirementRepository;
    private final SkillLifecycleService skillLifecycleService;
    private final ModelCatalogService modelCatalogService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public RuntimeAgentAdminService(
            RuntimeAgentRepository agentRepository,
            RuntimeAgentDraftRepository draftRepository,
            RuntimeAgentVersionRepository versionRepository,
            RuntimeAgentSkillBindingRepository skillBindingRepository,
            RuntimeAgentToolBindingRepository toolBindingRepository,
            RuntimeModuleBindingRepository moduleBindingRepository,
            RuntimeModelRetirementRepository modelRetirementRepository,
            SkillLifecycleService skillLifecycleService,
            ModelCatalogService modelCatalogService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.agentRepository = agentRepository;
        this.draftRepository = draftRepository;
        this.versionRepository = versionRepository;
        this.skillBindingRepository = skillBindingRepository;
        this.toolBindingRepository = toolBindingRepository;
        this.moduleBindingRepository = moduleBindingRepository;
        this.modelRetirementRepository = modelRetirementRepository;
        this.skillLifecycleService = skillLifecycleService;
        this.modelCatalogService = modelCatalogService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional(readOnly = true)
    public PageResult<RuntimeViews.RuntimeAgentView> listAgents(
            int page, int size, String keyword, String status,
            Boolean includeDeleted, Long ownerUserId) {
        validatePage(page, size);
        Specification<RuntimeAgentEntity> spec = (root, query, cb) -> cb.conjunction();
        if (!Boolean.TRUE.equals(includeDeleted)) {
            spec = spec.and((root, query, cb) -> cb.isNull(root.get("deletedAt")));
        }
        if (StringUtils.hasText(status)) {
            String normalized = status.trim().toUpperCase();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), normalized));
        }
        if (ownerUserId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ownerUserId"), ownerUserId));
        }
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("agentCode")), pattern)));
        }
        Page<RuntimeAgentEntity> result = agentRepository.findAll(
                spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(
                result.getContent().stream().map(this::toAgentView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeAgentView getAgent(long agentId) {
        return toAgentView(requireAgent(agentId));
    }

    @Transactional
    public RuntimeViews.RuntimeAgentView createAgent(
            String agentCode, String name, String description, String iconUrl,
            String visibility, LocalPrincipal actor) {
        String normalizedCode = requireText(agentCode, "RUNTIME_AGENT_CODE_REQUIRED", "Agent code is required.").trim();
        if (!normalizedCode.matches(AGENT_CODE_PATTERN)) {
            throw new ValidationException(
                    "INVALID_RUNTIME_AGENT_CODE",
                    "Agent code must start with a lowercase letter and contain only lowercase letters, digits, dots, underscores, and hyphens.");
        }
        if (agentRepository.existsByAgentCode(normalizedCode)) {
            throw new ConflictException("RUNTIME_AGENT_CODE_CONFLICT", "An agent with this code already exists.");
        }
        String normalizedName = requireLength(name, 200, "Agent name is required.");
        String normalizedVisibility = normalizeChoice(
                visibility == null ? "PRIVATE" : visibility, VISIBILITIES,
                "INVALID_RUNTIME_AGENT_VISIBILITY", "Visibility must be PRIVATE or PUBLIC.");
        Instant now = clock.instant();
        RuntimeAgentEntity saved = agentRepository.save(new RuntimeAgentEntity(
                normalizedCode, normalizedName, description, iconUrl, normalizedVisibility,
                "ACTIVE", actor.id(), now));
        return toAgentView(saved);
    }

    @Transactional
    public RuntimeViews.RuntimeAgentView updateIdentity(
            long agentId, String name, String description, String iconUrl,
            String visibility, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        String normalizedName = requireLength(name, 200, "Agent name is required.");
        String normalizedVisibility = normalizeChoice(
                visibility == null ? agent.getVisibility() : visibility, VISIBILITIES,
                "INVALID_RUNTIME_AGENT_VISIBILITY", "Visibility must be PRIVATE or PUBLIC.");
        agent.updateIdentity(normalizedName, description, iconUrl, normalizedVisibility, clock.instant());
        return toAgentView(agentRepository.save(agent));
    }

    @Transactional
    public RuntimeViews.RuntimeAgentView updateStatus(
            long agentId, String status, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        String normalized = normalizeChoice(
                status, STATUSES, "INVALID_RUNTIME_AGENT_STATUS", "Status must be ACTIVE or DISABLED.");
        agent.updateStatus(normalized, clock.instant());
        return toAgentView(agentRepository.save(agent));
    }

    @Transactional
    public RuntimeViews.RuntimeAgentView removeAgent(
            long agentId, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        if (agent.getDeletedAt() != null) {
            throw new ConflictException("RUNTIME_AGENT_ALREADY_DELETED", "Agent is already deleted.");
        }
        agent.markDeleted(clock.instant());
        return toAgentView(agentRepository.save(agent));
    }

    @Transactional
    public RuntimeViews.RuntimeAgentView restoreAgent(long agentId) {
        RuntimeAgentEntity agent = requireAgent(agentId);
        if (agent.getDeletedAt() == null) {
            throw new ConflictException("RUNTIME_AGENT_NOT_DELETED", "Agent is not deleted.");
        }
        agent.markRestored(clock.instant());
        return toAgentView(agentRepository.save(agent));
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeAgentDraftView getDraft(
            long agentId, Long baseVersionId, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        RuntimeAgentDraftEntity draft = draftRepository
                .findByAgentIdAndOwnerUserId(agentId, actor.id()).orElse(null);
        if (draft != null) {
            return toDraftView(draft);
        }
        Long seedVersionId = baseVersionId != null ? baseVersionId : agent.getCurrentVersionId();
        RuntimeAgentPayload payload;
        if (seedVersionId == null) {
            payload = emptyPayload();
        } else {
            RuntimeAgentVersionEntity seed = versionRepository.findByIdAndAgentId(seedVersionId, agentId)
                    .orElseThrow(() -> new NotFoundException(
                            "RUNTIME_AGENT_VERSION_NOT_FOUND", "Runtime agent version was not found."));
            payload = readPayload(seed.getPayloadJson());
        }
        return new RuntimeViews.RuntimeAgentDraftView(
                null, agentId, baseVersionId, false, null, null, null, payload);
    }

    @Transactional
    public RuntimeViews.RuntimeAgentDraftView createDraft(
            long agentId, Long baseVersionId, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        if (draftRepository.findByAgentIdAndOwnerUserId(agentId, actor.id()).isPresent()) {
            throw new ConflictException("RUNTIME_AGENT_DRAFT_CONFLICT", "An agent draft already exists.");
        }
        RuntimeAgentPayload payload = emptyPayload();
        if (baseVersionId != null) {
            RuntimeAgentVersionEntity base = versionRepository.findByIdAndAgentId(baseVersionId, agentId)
                    .orElseThrow(() -> new NotFoundException(
                            "RUNTIME_AGENT_VERSION_NOT_FOUND", "Runtime agent version was not found."));
            payload = readPayload(base.getPayloadJson());
        }
        String json = writePayload(payload);
        Instant now = clock.instant();
        RuntimeAgentDraftEntity saved = draftRepository.save(new RuntimeAgentDraftEntity(
                agentId, actor.id(), baseVersionId, json, sha256Hex(json), now));
        return toDraftView(saved);
    }

    @Transactional
    public RuntimeViews.RuntimeAgentDraftView saveDraft(
            long agentId, RuntimeAgentPayload payload, Long baseVersionId, String expectedDigest,
            LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        if (payload == null) {
            throw new ValidationException("RUNTIME_AGENT_DRAFT_REQUIRED", "Draft payload is required.");
        }
        if (baseVersionId != null) {
            versionRepository.findByIdAndAgentId(baseVersionId, agentId)
                    .orElseThrow(() -> new NotFoundException(
                            "RUNTIME_AGENT_VERSION_NOT_FOUND", "Runtime agent version was not found."));
        }
        String json = writePayload(payload);
        String digest = sha256Hex(json);
        Instant now = clock.instant();
        RuntimeAgentDraftEntity existing = draftRepository
                .findByAgentIdAndOwnerUserId(agentId, actor.id()).orElse(null);
        if (existing == null) {
            if (StringUtils.hasText(expectedDigest)) {
                throw draftDigestConflict();
            }
            return toDraftView(draftRepository.save(new RuntimeAgentDraftEntity(
                    agentId, actor.id(), baseVersionId, json, digest, now)));
        }
        if (StringUtils.hasText(expectedDigest) && !existing.getDigest().equals(expectedDigest.trim())) {
            throw draftDigestConflict();
        }
        Long effectiveBaseVersionId = baseVersionId != null ? baseVersionId : existing.getBaseVersionId();
        existing.updatePayload(effectiveBaseVersionId, json, digest, now);
        return toDraftView(draftRepository.save(existing));
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeValidationView validateDraft(
            long agentId, RuntimeAgentPayload payload, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        return validatePayload(agent, payload);
    }

    @Transactional
    public void discardDraft(long agentId, LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        RuntimeAgentDraftEntity draft = draftRepository
                .findByAgentIdAndOwnerUserId(agentId, actor.id())
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_DRAFT_NOT_FOUND", "Runtime agent draft was not found."));
        draftRepository.delete(draft);
    }

    @Transactional
    public RuntimeViews.RuntimeAgentVersionView publishDraft(
            long agentId, String version, String expectedDigest,
            LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        RuntimeAgentDraftEntity draft = draftRepository
                .findByAgentIdAndOwnerUserId(agentId, actor.id())
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_DRAFT_NOT_FOUND", "Runtime agent draft was not found."));
        if (!StringUtils.hasText(expectedDigest) || !draft.getDigest().equals(expectedDigest.trim())) {
            throw draftDigestConflict();
        }
        String normalizedVersion = requireText(
                version, "RUNTIME_AGENT_VERSION_REQUIRED", "Agent version is required.").trim();
        if (normalizedVersion.length() > 64 || !normalizedVersion.matches(VERSION_PATTERN)) {
            throw new ValidationException(
                    "INVALID_RUNTIME_AGENT_VERSION", "Agent version must use semantic version format.");
        }
        RuntimeAgentPayload payload = readPayload(draft.getPayloadJson());
        RuntimeViews.RuntimeValidationView validation = validatePayload(agent, payload);
        if (!validation.valid()) {
            RuntimeViews.RuntimeValidationIssue first = validation.issues().getFirst();
            throw new ValidationException(
                    "RUNTIME_AGENT_DRAFT_INVALID",
                    "Runtime agent draft is invalid: " + first.field() + ": " + first.message());
        }
        if (versionRepository.existsByAgentIdAndVersion(agentId, normalizedVersion)) {
            throw new ConflictException(
                    "RUNTIME_AGENT_VERSION_CONFLICT", "This runtime agent version already exists.");
        }
        String payloadJson = writePayload(payload);
        String packageDigest = sha256Hex(payloadJson + "\n" + normalizedVersion);
        if (versionRepository.existsByAgentIdAndPackageDigest(agentId, packageDigest)) {
            throw new ConflictException(
                    "RUNTIME_AGENT_PACKAGE_DIGEST_CONFLICT",
                    "This package digest is already published for this runtime agent.");
        }
        Instant now = clock.instant();
        RuntimeAgentVersionEntity versionEntity = versionRepository.save(
                new RuntimeAgentVersionEntity(agentId, normalizedVersion, payloadJson, packageDigest, now));
        for (RuntimeAgentPayload.SkillBinding binding : payload.skillBindings()) {
            SkillLifecycleViews.SkillVersionDetailView skillVersion =
                    skillLifecycleService.getVersion(binding.skillVersionId());
            SkillLifecycleViews.SkillAdminView skill = skillLifecycleService.getSkill(skillVersion.skillId());
            skillBindingRepository.save(new RuntimeAgentSkillBindingEntity(
                    versionEntity.getId(), skill.id(), skillVersion.id(),
                    skill.code(), skillVersion.packageDigest(), now));
        }
        for (RuntimeAgentPayload.ToolBinding binding : payload.toolBindings()) {
            toolBindingRepository.save(new RuntimeAgentToolBindingEntity(
                    versionEntity.getId(), binding.toolCode().trim(),
                    binding.contractVersion().trim(), binding.schemaDigest().trim(), now));
        }
        draftRepository.delete(draft);
        return toVersionView(versionEntity, agent);
    }

    @Transactional(readOnly = true)
    public PageResult<RuntimeViews.RuntimeAgentVersionView> listVersions(
            long agentId, int page, int size, LocalPrincipal actor, boolean ownerOnly) {
        validatePage(page, size);
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        Page<RuntimeAgentVersionEntity> result = versionRepository
                .findByAgentIdOrderByCreatedAtDescIdDesc(agentId, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(version -> toVersionView(version, agent)).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeAgentVersionView getVersion(long versionId) {
        RuntimeAgentVersionEntity version = versionRepository.findById(versionId)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_VERSION_NOT_FOUND", "Runtime agent version was not found."));
        RuntimeAgentEntity agent = requireAgent(version.getAgentId());
        return toVersionView(version, agent);
    }

    @Transactional
    public RuntimeViews.RuntimeAgentVersionView activateVersion(
            long agentId, long versionId, Long expectedCurrentVersionId,
            LocalPrincipal actor, boolean ownerOnly) {
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        requireAccess(agent, actor, ownerOnly);
        RuntimeAgentVersionEntity version = versionRepository.findByIdAndAgentId(versionId, agentId)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_VERSION_NOT_FOUND", "Runtime agent version was not found."));
        if (expectedCurrentVersionId != null
                && !Objects.equals(expectedCurrentVersionId, agent.getCurrentVersionId())) {
            throw new ConflictException(
                    "RUNTIME_AGENT_CURRENT_VERSION_CONFLICT",
                    "The current runtime agent version changed since it was observed.");
        }
        agent.activateVersion(versionId, clock.instant());
        agentRepository.save(agent);
        return toVersionView(version, agent);
    }

    @Transactional(readOnly = true)
    public List<RuntimeViews.RuntimeModelOptionView> listModelOptions() {
        Set<String> retired = new HashSet<>();
        for (RuntimeModelRetirementEntity entity : modelRetirementRepository.findAll()) {
            retired.add(entity.getModelCode());
        }
        return modelCatalogService.listAvailableModels("TEXT", 0, 100).items().stream()
                .filter(model -> !retired.contains(model.modelCode()))
                .map(RuntimeAgentAdminService::toModelOption)
                .toList();
    }

    @Transactional(readOnly = true)
    public List<SkillLifecycleViews.SkillOptionView> listSkillOptions() {
        return skillLifecycleService.listSkillOptions();
    }

    @Transactional(readOnly = true)
    public List<RuntimeViews.RuntimeToolOptionView> listToolOptions() {
        return TOOL_OPTIONS;
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeBuiltinSkillStatusView getBuiltinSkillDependencies() {
        return builtinSkillStatus(null);
    }

    @Transactional
    public RuntimeViews.RuntimeBuiltinSkillStatusView prepareBuiltinSkillDependencies(LocalPrincipal actor) {
        for (BuiltinSkill builtin : BUILTIN_SKILLS) {
            SkillLifecycleViews.SkillAdminView skill = skillLifecycleService
                    .findSkillByCode(builtin.code()).orElse(null);
            if (skill == null) {
                skill = skillLifecycleService.createSkill(
                        builtin.code(), builtin.name(), builtin.description(), builtin.description(),
                        null, "PRIVATE", "ENTRYPOINT", actor);
            }
            if (skill.currentVersionId() == null) {
                SkillLifecycleViews.SkillDraftView draft =
                        skillLifecycleService.getDraft(skill.id(), null, actor, false);
                if (!draft.persisted()) {
                    SkillDraftPayload payload = new SkillDraftPayload(
                            builtin.systemPrompt(),
                            builtin.description(),
                            "{\"type\":\"object\"}",
                            "{\"type\":\"object\"}",
                            null,
                            List.of(),
                            4096,
                            8192,
                            1024,
                            null,
                            List.of(),
                            List.of());
                    skillLifecycleService.saveDraft(
                            skill.id(), payload, null, null, actor, false);
                }
            }
        }
        return builtinSkillStatus(actor);
    }

    @Transactional(readOnly = true)
    public List<RuntimeViews.RuntimeModuleBindingView> listModuleBindings() {
        return moduleBindingRepository.findAllByOrderByModuleCodeAsc().stream()
                .map(this::toModuleBindingView)
                .toList();
    }

    @Transactional
    public RuntimeViews.RuntimeModuleBindingView activateModuleBinding(
            String moduleCode, long agentId, long versionId, long expectedRevision,
            LocalPrincipal actor) {
        String normalizedModuleCode = requireText(
                moduleCode, "RUNTIME_MODULE_REQUIRED", "Module code is required.").trim().toUpperCase();
        RuntimeModuleBindingEntity binding = moduleBindingRepository
                .findByModuleCodeForUpdate(normalizedModuleCode)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_MODULE_BINDING_NOT_FOUND", "Runtime module binding was not found."));
        if (binding.getRevision() != expectedRevision) {
            throw new ConflictException(
                    "RUNTIME_MODULE_BINDING_CONFLICT", "The module binding revision changed.");
        }
        RuntimeAgentEntity agent = requireActiveAgent(agentId);
        RuntimeAgentVersionEntity version = versionRepository.findByIdAndAgentId(versionId, agentId)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_VERSION_NOT_FOUND", "Runtime agent version was not found."));
        binding.bind(agentId, version.getId(), actor.id(), clock.instant());
        moduleBindingRepository.save(binding);
        return toModuleBindingView(binding);
    }

    private RuntimeViews.RuntimeBuiltinSkillStatusView builtinSkillStatus(LocalPrincipal actor) {
        List<RuntimeViews.RuntimeBuiltinSkillView> items = new ArrayList<>();
        boolean allPrepared = true;
        for (BuiltinSkill builtin : BUILTIN_SKILLS) {
            SkillLifecycleViews.SkillAdminView skill = skillLifecycleService
                    .findSkillByCode(builtin.code()).orElse(null);
            if (skill == null) {
                allPrepared = false;
                items.add(new RuntimeViews.RuntimeBuiltinSkillView(
                        builtin.code(), builtin.name(), builtin.description(), "MISSING",
                        null, null, null));
                continue;
            }
            String status;
            if (skill.currentVersionId() != null) {
                status = "PUBLISHED".equals(skill.status()) ? "PUBLISHED" : "DISABLED";
            } else {
                status = "DRAFT_PREPARED";
                allPrepared = false;
            }
            String draftDigest = null;
            if (actor != null && skill.currentVersionId() == null) {
                draftDigest = skillLifecycleService
                        .getDraft(skill.id(), null, actor, false).digest();
            }
            items.add(new RuntimeViews.RuntimeBuiltinSkillView(
                    builtin.code(), builtin.name(), builtin.description(), status,
                    skill.id(), skill.currentVersionId(), draftDigest));
        }
        return new RuntimeViews.RuntimeBuiltinSkillStatusView(items, allPrepared);
    }

    private RuntimeViews.RuntimeValidationView validatePayload(
            RuntimeAgentEntity agent, RuntimeAgentPayload payload) {
        List<RuntimeViews.RuntimeValidationIssue> issues = new ArrayList<>();
        if (payload == null) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("payload", "Draft payload is required."));
            return new RuntimeViews.RuntimeValidationView(false, issues);
        }
        if (!StringUtils.hasText(payload.systemPrompt())) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("systemPrompt", "System prompt is required."));
        } else if (payload.systemPrompt().length() > 100_000) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("systemPrompt", "System prompt is too long."));
        }
        if (payload.mainMarkdown() != null && payload.mainMarkdown().length() > 100_000) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("mainMarkdown", "Main markdown is too long."));
        }
        String executorType = payload.executorType() == null ? "ASSISTANT_LOOP" : payload.executorType();
        if (!EXECUTOR_TYPES.contains(executorType)) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("executorType", "Executor type is invalid."));
        }
        if (payload.protocolVersion() != null && payload.protocolVersion().length() > 64) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("protocolVersion", "Protocol version is too long."));
        }
        if (!StringUtils.hasText(payload.defaultModelCode())) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("defaultModelCode", "Default model code is required."));
        } else {
            boolean available = modelCatalogService.listAvailableModels("TEXT", 0, 100).items().stream()
                    .anyMatch(model -> model.modelCode().equals(payload.defaultModelCode().trim()));
            if (!available) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "defaultModelCode", "Text model is not available: " + payload.defaultModelCode()));
            }
        }
        if (payload.selectableModelCodes().isEmpty()) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "selectableModelCodes", "At least one selectable model is required."));
        } else if (payload.selectableModelCodes().size() > 20) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "selectableModelCodes", "At most 20 selectable models are allowed."));
        } else if (!payload.selectableModelCodes().contains(payload.defaultModelCode())) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "defaultModelCode", "Default model must be one of the selectable models."));
        }
        checkSchema(issues, "inputSchemaJson", payload.inputSchemaJson());
        checkSchema(issues, "outputSchemaJson", payload.outputSchemaJson());
        if (payload.temperatureBasisPoints() != null
                && (payload.temperatureBasisPoints() < 0 || payload.temperatureBasisPoints() > 200)) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "temperatureBasisPoints", "Temperature basis points must be between 0 and 200."));
        }
        if (payload.maxTurns() != null && (payload.maxTurns() < 1 || payload.maxTurns() > 64)) {
            issues.add(new RuntimeViews.RuntimeValidationIssue("maxTurns", "maxTurns must be between 1 and 64."));
        }
        if (payload.maxToolCalls() != null && (payload.maxToolCalls() < 1 || payload.maxToolCalls() > 64)) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "maxToolCalls", "maxToolCalls must be between 1 and 64."));
        }
        if (payload.checkpointPolicy() != null
                && !CHECKPOINT_POLICIES.contains(payload.checkpointPolicy())) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "checkpointPolicy", "Checkpoint policy is invalid."));
        }
        if (payload.responsePolicyMode() != null
                && !RESPONSE_POLICY_MODES.contains(payload.responsePolicyMode())) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "responsePolicyMode", "Response policy mode is invalid."));
        }
        if (payload.maxRepairAttempts() != null
                && (payload.maxRepairAttempts() < 0 || payload.maxRepairAttempts() > 2)) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "maxRepairAttempts", "maxRepairAttempts must be between 0 and 2."));
        }
        if (payload.skillBindings().size() > 64) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "skillBindings", "At most 64 skill bindings are allowed."));
        }
        Set<Long> boundSkills = new HashSet<>();
        for (RuntimeAgentPayload.SkillBinding binding : payload.skillBindings()) {
            if (binding == null || binding.skillId() == null || binding.skillVersionId() == null) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "skillBindings", "Skill binding requires skillId and skillVersionId."));
                continue;
            }
            if (!boundSkills.add(binding.skillId())) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "skillBindings", "Skill bindings must reference unique skills."));
            }
            SkillLifecycleViews.SkillVersionDetailView version = skillLifecycleService
                    .findVersion(binding.skillVersionId()).orElse(null);
            boolean found = version != null
                    && version.skillId() == binding.skillId().longValue()
                    && !version.trial();
            if (!found) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "skillBindings.skillVersionId", "Skill binding version was not found for the skill."));
            }
        }
        if (payload.toolBindings().size() > 65) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "toolBindings", "At most 65 tool bindings are allowed."));
        }
        Set<String> boundTools = new HashSet<>();
        Set<String> knownTools = new HashSet<>();
        for (RuntimeViews.RuntimeToolOptionView tool : TOOL_OPTIONS) {
            knownTools.add(tool.toolCode());
        }
        for (RuntimeAgentPayload.ToolBinding binding : payload.toolBindings()) {
            if (binding == null || !StringUtils.hasText(binding.toolCode())
                    || !knownTools.contains(binding.toolCode().trim())) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "toolBindings.toolCode", "Tool binding refers to an unknown tool."));
                continue;
            }
            if (!boundTools.add(binding.toolCode().trim())) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "toolBindings", "Tool bindings must reference unique tool codes."));
            }
            if (!StringUtils.hasText(binding.contractVersion())
                    || binding.contractVersion().length() > 64) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "toolBindings.contractVersion", "Tool contract version is required."));
            }
            if (!StringUtils.hasText(binding.schemaDigest()) || binding.schemaDigest().length() > 64) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "toolBindings.schemaDigest", "Tool schema digest is required."));
            }
        }
        if (payload.resources().size() > 64) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(
                    "resources", "At most 64 resources are allowed."));
        }
        Set<String> paths = new HashSet<>();
        for (RuntimeAgentPayload.Resource resource : payload.resources()) {
            if (resource == null || !StringUtils.hasText(resource.path())
                    || !resource.path().matches(RELATION_PATH_PATTERN) || resource.path().contains("..")) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "resources.path", "Resource path must be a safe references/ path."));
                continue;
            }
            if (!paths.add(resource.path())) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "resources.path", "Resource paths must be unique."));
            }
            if (!StringUtils.hasText(resource.contentType()) || resource.contentType().length() > 128) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "resources.contentType", "Resource contentType is required."));
            }
            if (resource.content() == null || resource.content().length() > 102_400) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(
                        "resources.content", "Resource content is too long."));
            }
        }
        return new RuntimeViews.RuntimeValidationView(issues.isEmpty(), issues);
    }

    private void checkSchema(
            List<RuntimeViews.RuntimeValidationIssue> issues, String field, String schema) {
        if (!StringUtils.hasText(schema)) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(field, "Schema JSON is required."));
            return;
        }
        if (schema.length() > 100_000) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(field, "Schema JSON is too long."));
            return;
        }
        try {
            JsonNode node = objectMapper.readTree(schema);
            if (node == null || !node.isObject()) {
                issues.add(new RuntimeViews.RuntimeValidationIssue(field, "Schema must be a JSON object."));
            }
        } catch (JacksonException exception) {
            issues.add(new RuntimeViews.RuntimeValidationIssue(field, "Schema must be a JSON object."));
        }
    }

    private RuntimeViews.RuntimeAgentView toAgentView(RuntimeAgentEntity agent) {
        List<RuntimeViews.RuntimeAgentVersionView> versions = versionRepository
                .findByAgentIdOrderByCreatedAtDescIdDesc(agent.getId()).stream()
                .map(version -> toVersionView(version, agent))
                .toList();
        return new RuntimeViews.RuntimeAgentView(
                agent.getId(), agent.getAgentCode(), agent.getName(), agent.getDescription(),
                agent.getIconUrl(), agent.getVisibility(), agent.getStatus(), agent.getOwnerUserId(),
                agent.getCurrentVersionId(), agent.getDeletedAt(), agent.getCreatedAt(),
                agent.getUpdatedAt(), versions);
    }

    private RuntimeViews.RuntimeAgentVersionView toVersionView(
            RuntimeAgentVersionEntity version, RuntimeAgentEntity agent) {
        List<RuntimeViews.RuntimeSkillBindingView> skillBindings = skillBindingRepository
                .findByAgentVersionIdOrderBySkillIdAsc(version.getId()).stream()
                .map(binding -> new RuntimeViews.RuntimeSkillBindingView(
                        binding.getId(), binding.getSkillId(), binding.getSkillVersionId(),
                        binding.getSkillCode(), binding.getPackageDigest()))
                .toList();
        List<RuntimeViews.RuntimeToolBindingView> toolBindings = toolBindingRepository
                .findByAgentVersionIdOrderByToolCodeAsc(version.getId()).stream()
                .map(binding -> new RuntimeViews.RuntimeToolBindingView(
                        binding.getId(), binding.getToolCode(),
                        binding.getContractVersion(), binding.getSchemaDigest()))
                .toList();
        return new RuntimeViews.RuntimeAgentVersionView(
                version.getId(), version.getAgentId(), version.getVersion(),
                version.getPayloadJson(), version.getPackageDigest(),
                Objects.equals(agent.getCurrentVersionId(), version.getId()),
                version.getCreatedAt(), skillBindings, toolBindings);
    }

    private RuntimeViews.RuntimeAgentDraftView toDraftView(RuntimeAgentDraftEntity draft) {
        return new RuntimeViews.RuntimeAgentDraftView(
                draft.getId(), draft.getAgentId(), draft.getBaseVersionId(), true,
                draft.getDigest(), draft.getCreatedAt(), draft.getUpdatedAt(),
                readPayload(draft.getPayloadJson()));
    }

    private RuntimeViews.RuntimeModuleBindingView toModuleBindingView(RuntimeModuleBindingEntity binding) {
        RuntimeAgentEntity agent = binding.getAgentId() == null
                ? null : agentRepository.findById(binding.getAgentId()).orElse(null);
        RuntimeAgentVersionEntity version = binding.getAgentVersionId() == null
                ? null : versionRepository.findById(binding.getAgentVersionId()).orElse(null);
        return new RuntimeViews.RuntimeModuleBindingView(
                binding.getModuleCode(), binding.getName(), binding.getAgentId(),
                binding.getAgentVersionId(), agent == null ? null : agent.getAgentCode(),
                version == null ? null : version.getVersion(), binding.getRevision(),
                binding.getUpdatedAt());
    }

    private RuntimeAgentPayload emptyPayload() {
        return new RuntimeAgentPayload(
                "", "", "ASSISTANT_LOOP", "assistant-loop/v1", "text.chat",
                null, List.of(), 70, 12, 12, "TOOL_BOUNDARY",
                "{\"type\":\"object\"}", "{\"type\":\"object\"}",
                "NATIVE_TOOL_STREAM", 0, List.of(), List.of(), List.of());
    }

    private RuntimeAgentPayload readPayload(String json) {
        try {
            return objectMapper.readValue(json, RuntimeAgentPayload.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored runtime agent payload is not valid JSON.", exception);
        }
    }

    private String writePayload(RuntimeAgentPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Runtime agent payload could not be serialized.", exception);
        }
    }

    private RuntimeAgentEntity requireAgent(long agentId) {
        return agentRepository.findById(agentId)
                .orElseThrow(() -> new NotFoundException(
                        "RUNTIME_AGENT_NOT_FOUND", "Runtime agent was not found."));
    }

    private RuntimeAgentEntity requireActiveAgent(long agentId) {
        RuntimeAgentEntity agent = requireAgent(agentId);
        if (agent.getDeletedAt() != null) {
            throw new NotFoundException("RUNTIME_AGENT_NOT_FOUND", "Runtime agent was not found.");
        }
        return agent;
    }

    private void requireAccess(RuntimeAgentEntity agent, LocalPrincipal actor, boolean ownerOnly) {
        if (ownerOnly && agent.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "RUNTIME_AGENT_ACCESS_DENIED", "You do not have access to this runtime agent.");
        }
    }

    private static RuntimeViews.RuntimeModelOptionView toModelOption(AvailableModelView model) {
        return new RuntimeViews.RuntimeModelOptionView(
                model.modelCode(), model.displayName(), model.capability(), model.unitCost(),
                model.providerCode(), model.providerDisplayName(), model.protocol());
    }

    private static ConflictException draftDigestConflict() {
        return new ConflictException(
                "RUNTIME_AGENT_DRAFT_DIGEST_CONFLICT",
                "The runtime agent draft changed since its digest was observed.");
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

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value;
    }

    private static String requireLength(String value, int maxLength, String message) {
        if (!StringUtils.hasText(value) || value.trim().length() > maxLength) {
            throw new ValidationException("INVALID_RUNTIME_AGENT_REQUEST", message);
        }
        return value.trim();
    }

    private static String normalizeChoice(
            String value, Set<String> allowed, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        String normalized = value.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw new ValidationException(code, message);
        }
        return normalized;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }

    private record BuiltinSkill(String code, String name, String description, String systemPrompt) {
    }
}
