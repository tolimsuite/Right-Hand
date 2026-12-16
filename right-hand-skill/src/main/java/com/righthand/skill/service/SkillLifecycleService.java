package com.righthand.skill.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.model.service.AvailableModelView;
import com.righthand.model.service.ModelCatalogService;
import com.righthand.skill.infrastructure.persistence.SkillDependencyEntity;
import com.righthand.skill.infrastructure.persistence.SkillDependencyRepository;
import com.righthand.skill.infrastructure.persistence.SkillDraftEntity;
import com.righthand.skill.infrastructure.persistence.SkillDraftRepository;
import com.righthand.skill.infrastructure.persistence.SkillEntity;
import com.righthand.skill.infrastructure.persistence.SkillPublicationSettingEntity;
import com.righthand.skill.infrastructure.persistence.SkillPublicationSettingRepository;
import com.righthand.skill.infrastructure.persistence.SkillRepository;
import com.righthand.skill.infrastructure.persistence.SkillResourceEntity;
import com.righthand.skill.infrastructure.persistence.SkillResourceRepository;
import com.righthand.skill.infrastructure.persistence.SkillVersionEntity;
import com.righthand.skill.infrastructure.persistence.SkillVersionRepository;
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
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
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
import tools.jackson.databind.node.ArrayNode;
import tools.jackson.databind.node.ObjectNode;

@Service
public class SkillLifecycleService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final String STATUS_PUBLISHED = "PUBLISHED";
    private static final String STATUS_DISABLED = "DISABLED";
    private static final Set<String> SKILL_STATUSES = Set.of(STATUS_PUBLISHED, STATUS_DISABLED);
    private static final Set<String> VISIBILITIES = Set.of("PRIVATE", "PUBLIC");
    private static final Set<String> INVOCATION_SCOPES = Set.of("ENTRYPOINT", "INTERNAL");
    private static final int MAX_SYSTEM_PROMPT_LENGTH = 100_000;
    private static final int MAX_SCHEMA_LENGTH = 100_000;
    private static final int MAX_RESOURCE_CONTENT_LENGTH = 102_400;
    private static final int MAX_OUTPUT_TOKENS = 1_600_000;
    private static final int MAX_CONTEXT_TOKENS = 1_600_000;
    private static final int MIN_CONTEXT_TOKENS = 1024;
    private static final String SKILL_CODE_PATTERN = "[a-z][a-z0-9_]{1,63}";
    private static final String RELATION_KEY_PATTERN = "[a-z0-9][a-z0-9._-]{0,63}";
    private static final String RESOURCE_PATH_PATTERN = "references/[a-z0-9][a-z0-9._/-]{0,180}";
    private static final String VERSION_PATTERN = "[0-9]+[.][0-9]+[.][0-9]+(?:[-+][A-Za-z0-9.-]+)?";

    private final SkillRepository skillRepository;
    private final SkillVersionRepository versionRepository;
    private final SkillDraftRepository draftRepository;
    private final SkillDependencyRepository dependencyRepository;
    private final SkillResourceRepository resourceRepository;
    private final SkillPublicationSettingRepository publicationSettingRepository;
    private final ModelCatalogService modelCatalogService;
    private final SkillExecutionService skillExecutionService;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SkillLifecycleService(
            SkillRepository skillRepository,
            SkillVersionRepository versionRepository,
            SkillDraftRepository draftRepository,
            SkillDependencyRepository dependencyRepository,
            SkillResourceRepository resourceRepository,
            SkillPublicationSettingRepository publicationSettingRepository,
            ModelCatalogService modelCatalogService,
            SkillExecutionService skillExecutionService,
            ObjectMapper objectMapper,
            Clock clock) {
        this.skillRepository = skillRepository;
        this.versionRepository = versionRepository;
        this.draftRepository = draftRepository;
        this.dependencyRepository = dependencyRepository;
        this.resourceRepository = resourceRepository;
        this.publicationSettingRepository = publicationSettingRepository;
        this.modelCatalogService = modelCatalogService;
        this.skillExecutionService = skillExecutionService;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public SkillLifecycleViews.SkillAdminView createSkill(
            String code,
            String name,
            String description,
            String capabilityDescription,
            String iconUrl,
            String visibility,
            String invocationScope,
            LocalPrincipal actor) {
        String normalizedCode = requireText(code, "SKILL_CODE_REQUIRED", "Skill code is required.").trim();
        if (!normalizedCode.matches(SKILL_CODE_PATTERN)) {
            throw new ValidationException(
                    "INVALID_SKILL_CODE",
                    "Skill code must start with a lowercase letter and contain only lowercase letters, digits, and underscores.");
        }
        if (skillRepository.existsByCode(normalizedCode)) {
            throw new ConflictException("SKILL_CODE_CONFLICT", "A skill with this code already exists.");
        }
        String normalizedName = requireLength(name, "Skill name is required.", 200);
        String normalizedVisibility = normalizeChoice(visibility == null ? "PRIVATE" : visibility, VISIBILITIES, "INVALID_SKILL_VISIBILITY", "Skill visibility must be PRIVATE or PUBLIC.");
        String normalizedScope = normalizeChoice(invocationScope == null ? "ENTRYPOINT" : invocationScope, INVOCATION_SCOPES, "INVALID_SKILL_INVOCATION_SCOPE", "Skill invocation scope must be ENTRYPOINT or INTERNAL.");
        if ("PUBLIC".equals(normalizedVisibility) && !actor.isAdmin() && !currentSetting().isAllowUserPublicSkills()) {
            throw new ConflictException("SKILL_PUBLICATION_DISABLED", "User skill publication is disabled.");
        }
        Instant now = clock.instant();
        SkillEntity saved = skillRepository.save(new SkillEntity(
                normalizedCode,
                normalizedName,
                optionalText(description, 4000, "INVALID_SKILL_DESCRIPTION", "Skill description is too long."),
                optionalText(capabilityDescription, 4000, "INVALID_SKILL_CAPABILITY_DESCRIPTION", "Skill capability description is too long."),
                optionalUrl(iconUrl, "INVALID_SKILL_ICON_URL", "Skill icon URL is too long."),
                normalizedVisibility,
                normalizedScope,
                STATUS_PUBLISHED,
                actor.id(),
                now));
        return toAdminView(saved);
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillAdminView> listSkills(
            int page, int size, String keyword, String status, String visibility,
            Boolean includeDeleted, Long ownerUserId) {
        validatePage(page, size);
        Specification<SkillEntity> spec = (root, query, cb) -> cb.conjunction();
        if (!Boolean.TRUE.equals(includeDeleted)) {
            spec = spec.and((root, query, cb) -> cb.isNull(root.get("deletedAt")));
        }
        if (StringUtils.hasText(status)) {
            String normalizedStatus = status.trim().toUpperCase();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("status"), normalizedStatus));
        }
        if (StringUtils.hasText(visibility)) {
            String normalizedVisibility = visibility.trim().toUpperCase();
            spec = spec.and((root, query, cb) -> cb.equal(root.get("visibility"), normalizedVisibility));
        }
        if (ownerUserId != null) {
            spec = spec.and((root, query, cb) -> cb.equal(root.get("ownerUserId"), ownerUserId));
        }
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("code")), pattern)));
        }
        Page<SkillEntity> result = skillRepository.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Direction.DESC, "id")));
        return new PageResult<>(result.getContent().stream().map(this::toAdminView).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillAdminView> listOwnedSkills(
            long ownerUserId, int page, int size, String keyword, String status) {
        return listSkills(page, size, keyword, status, null, false, ownerUserId);
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillAdminView getSkill(long skillId) {
        return toAdminView(requireSkill(skillId));
    }

    @Transactional
    public SkillLifecycleViews.SkillAdminView updateIdentity(
            long skillId, String name, String description, String capabilityDescription,
            String iconUrl, String visibility, String invocationScope, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        String normalizedName = requireLength(name, "Skill name is required.", 200);
        String normalizedVisibility = normalizeChoice(visibility == null ? skill.getVisibility() : visibility, VISIBILITIES, "INVALID_SKILL_VISIBILITY", "Skill visibility must be PRIVATE or PUBLIC.");
        String normalizedScope = normalizeChoice(invocationScope == null ? skill.getInvocationScope() : invocationScope, INVOCATION_SCOPES, "INVALID_SKILL_INVOCATION_SCOPE", "Skill invocation scope must be ENTRYPOINT or INTERNAL.");
        if ("PUBLIC".equals(normalizedVisibility) && !"PUBLIC".equals(skill.getVisibility())
                && !actor.isAdmin() && !currentSetting().isAllowUserPublicSkills()) {
            throw new ConflictException("SKILL_PUBLICATION_DISABLED", "User skill publication is disabled.");
        }
        skill.updateIdentity(
                normalizedName,
                optionalText(description, 4000, "INVALID_SKILL_DESCRIPTION", "Skill description is too long."),
                optionalText(capabilityDescription, 4000, "INVALID_SKILL_CAPABILITY_DESCRIPTION", "Skill capability description is too long."),
                optionalUrl(iconUrl, "INVALID_SKILL_ICON_URL", "Skill icon URL is too long."),
                normalizedVisibility,
                normalizedScope,
                clock.instant());
        return toAdminView(skillRepository.save(skill));
    }

    @Transactional
    public SkillLifecycleViews.SkillAdminView updateStatus(
            long skillId, String status, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        String normalizedStatus = normalizeChoice(status, SKILL_STATUSES, "INVALID_SKILL_STATUS", "Skill status must be PUBLISHED or DISABLED.");
        skill.updateStatus(normalizedStatus, clock.instant());
        return toAdminView(skillRepository.save(skill));
    }

    @Transactional
    public void removeSkill(long skillId) {
        SkillEntity skill = requireSkill(skillId);
        if (skill.getDeletedAt() != null) {
            throw new ConflictException("SKILL_ALREADY_DELETED", "Skill is already deleted.");
        }
        skill.markDeleted(clock.instant());
        skillRepository.save(skill);
    }

    @Transactional
    public SkillLifecycleViews.SkillAdminView restoreSkill(long skillId) {
        SkillEntity skill = requireSkill(skillId);
        if (skill.getDeletedAt() == null) {
            throw new ConflictException("SKILL_NOT_DELETED", "Skill is not deleted.");
        }
        skill.markRestored(clock.instant());
        return toAdminView(skillRepository.save(skill));
    }

    @Transactional
    public SkillLifecycleViews.SkillAdminView updateCover(
            long skillId, String coverUrl, String coverAltText, Integer width, Integer height,
            LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        String normalizedUrl = requireText(coverUrl, "SKILL_COVER_REQUIRED", "Skill cover URL is required.").trim();
        if (normalizedUrl.length() > 1024) {
            throw new ValidationException("INVALID_SKILL_COVER", "Skill cover URL is too long.");
        }
        if (coverAltText != null && coverAltText.length() > 500) {
            throw new ValidationException("INVALID_SKILL_COVER", "Skill cover alt text is too long.");
        }
        if (width != null && width < 1 || height != null && height < 1) {
            throw new ValidationException("INVALID_SKILL_COVER", "Skill cover dimensions must be positive.");
        }
        skill.updateCover(normalizedUrl, coverAltText, width, height, clock.instant());
        return toAdminView(skillRepository.save(skill));
    }

    @Transactional
    public SkillLifecycleViews.SkillAdminView moderateUnpublish(long skillId, String reason, LocalPrincipal actor) {
        SkillEntity skill = requireActiveSkill(skillId);
        String normalizedReason = requireLength(reason, "Unpublish reason is required.", 500);
        skill.moderateUnpublish(normalizedReason, clock.instant());
        return toAdminView(skillRepository.save(skill));
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillPublicationSettingsView getPublicationSettings() {
        return toSettingView(currentSetting());
    }

    @Transactional
    public SkillLifecycleViews.SkillPublicationSettingsView updatePublicationSettings(boolean allow, LocalPrincipal actor) {
        SkillPublicationSettingEntity setting = publicationSettingRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> new SkillPublicationSettingEntity(true, null, clock.instant()));
        setting.update(allow, actor.id(), clock.instant());
        return toSettingView(publicationSettingRepository.save(setting));
    }

    @Transactional(readOnly = true)
    public List<SkillLifecycleViews.SkillModelOption> listModelOptions() {
        return modelCatalogService.listAllAvailableModels("TEXT").stream()
                .map(SkillLifecycleService::toModelOption)
                .toList();
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillOptionView> dependencyOptions(
            long parentSkillId, String keyword, int page, int size) {
        validatePage(page, size);
        requireSkill(parentSkillId);
        Specification<SkillEntity> spec = (root, query, cb) -> cb.and(
                cb.isNull(root.get("deletedAt")),
                cb.notEqual(root.get("id"), parentSkillId));
        if (StringUtils.hasText(keyword)) {
            String pattern = "%" + keyword.trim().toLowerCase() + "%";
            spec = spec.and((root, query, cb) -> cb.or(
                    cb.like(cb.lower(root.get("name")), pattern),
                    cb.like(cb.lower(root.get("code")), pattern)));
        }
        Page<SkillEntity> result = skillRepository.findAll(spec, PageRequest.of(page, size, Sort.by(Sort.Direction.ASC, "name")));
        return new PageResult<>(result.getContent().stream().map(this::toSkillOption).toList(), page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillDependencyLabel> dependencyVersionOptions(
            long childSkillId, String keyword, int page, int size) {
        validatePage(page, size);
        SkillEntity child = requireSkill(childSkillId);
        List<SkillVersionEntity> versions = versionRepository.findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(childSkillId);
        String normalizedKeyword = StringUtils.hasText(keyword) ? keyword.trim().toLowerCase() : null;
        List<SkillVersionEntity> filtered = versions.stream()
                .filter(version -> normalizedKeyword == null || version.getVersion().toLowerCase().contains(normalizedKeyword))
                .toList();
        int from = Math.min(filtered.size(), page * size);
        int to = Math.min(filtered.size(), from + size);
        List<SkillLifecycleViews.SkillDependencyLabel> items = filtered.subList(from, to).stream()
                .map(version -> new SkillLifecycleViews.SkillDependencyLabel(
                        version.getId(), child.getId(), child.getCode(), child.getName(),
                        version.getVersion(), version.getPackageDigest()))
                .toList();
        return new PageResult<>(items, page, size, filtered.size());
    }

    @Transactional(readOnly = true)
    public List<SkillLifecycleViews.SkillDependencyLabel> dependencyLabels(List<Long> versionIds) {
        if (versionIds == null) {
            throw new ValidationException("INVALID_DEPENDENCY_VERSION_IDS", "versionIds is required.");
        }
        List<SkillLifecycleViews.SkillDependencyLabel> labels = new ArrayList<>();
        for (Long versionId : versionIds) {
            if (versionId == null) {
                throw new ValidationException("INVALID_DEPENDENCY_VERSION_IDS", "versionIds must not contain null.");
            }
            SkillVersionEntity version = versionRepository.findById(versionId)
                    .orElseThrow(() -> new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found."));
            SkillEntity skill = requireSkill(version.getSkillId());
            labels.add(new SkillLifecycleViews.SkillDependencyLabel(
                    version.getId(), skill.getId(), skill.getCode(), skill.getName(),
                    version.getVersion(), version.getPackageDigest()));
        }
        return labels;
    }

    @Transactional(readOnly = true)
    public List<SkillLifecycleViews.SkillOptionView> listSkillOptions() {
        Specification<SkillEntity> spec = (root, query, cb) -> cb.isNull(root.get("deletedAt"));
        return skillRepository.findAll(spec, Sort.by(Sort.Direction.ASC, "id")).stream()
                .map(this::toSkillOption)
                .toList();
    }

    @Transactional(readOnly = true)
    public Optional<SkillLifecycleViews.SkillAdminView> findSkillByCode(String code) {
        if (!StringUtils.hasText(code)) {
            return Optional.empty();
        }
        return skillRepository.findByCode(code.trim())
                .filter(skill -> skill.getDeletedAt() == null)
                .map(this::toAdminView);
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillDraftView getDraft(
            long skillId, Long baseVersionId, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        SkillDraftEntity draft = draftRepository.findBySkillIdAndOwnerUserId(skillId, actor.id()).orElse(null);
        if (draft != null) {
            return toDraftView(draft);
        }
        Long seedVersionId = baseVersionId != null ? baseVersionId : skill.getCurrentVersionId();
        SkillDraftPayload payload;
        if (seedVersionId == null) {
            payload = emptyPayload();
        } else {
            SkillVersionEntity seedVersion = requireVersionOfSkill(seedVersionId, skillId);
            if (seedVersion.isTrial()) {
                throw new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found.");
            }
            payload = payloadFromVersion(seedVersion);
        }
        return new SkillLifecycleViews.SkillDraftView(
                null, skillId, baseVersionId, false, null, null, null, payload);
    }

    @Transactional
    public SkillLifecycleViews.SkillDraftView createDraft(
            long skillId, Long baseVersionId, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        if (draftRepository.findBySkillIdAndOwnerUserId(skillId, actor.id()).isPresent()) {
            throw new ConflictException("SKILL_DRAFT_CONFLICT", "A draft already exists for this skill.");
        }
        SkillDraftPayload payload = emptyPayload();
        if (baseVersionId != null) {
            SkillVersionEntity base = requireVersionOfSkill(baseVersionId, skillId);
            if (base.isTrial()) {
                throw new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found.");
            }
            payload = payloadFromVersion(base);
        }
        Instant now = clock.instant();
        String json = writePayload(payload);
        SkillDraftEntity draft = draftRepository.save(new SkillDraftEntity(
                skillId, actor.id(), baseVersionId, json, sha256Hex(json), now));
        return toDraftView(draft);
    }

    @Transactional
    public SkillLifecycleViews.SkillDraftView saveDraft(
            long skillId,
            SkillDraftPayload payload,
            Long baseVersionId,
            String expectedDigest,
            LocalPrincipal actor,
            boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        if (payload == null) {
            throw new ValidationException("SKILL_DRAFT_PAYLOAD_REQUIRED", "Draft payload is required.");
        }
        if (baseVersionId != null) {
            SkillVersionEntity base = requireVersionOfSkill(baseVersionId, skillId);
            if (base.isTrial()) {
                throw new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found.");
            }
        }
        String json = writePayload(payload);
        String digest = sha256Hex(json);
        Instant now = clock.instant();
        SkillDraftEntity existing = draftRepository.findBySkillIdAndOwnerUserId(skillId, actor.id()).orElse(null);
        if (existing == null) {
            if (StringUtils.hasText(expectedDigest)) {
                throw draftDigestConflict();
            }
            SkillDraftEntity draft = draftRepository.save(new SkillDraftEntity(
                    skillId, actor.id(), baseVersionId, json, digest, now));
            return toDraftView(draft);
        }
        if (StringUtils.hasText(expectedDigest) && !existing.getDigest().equals(expectedDigest.trim())) {
            throw draftDigestConflict();
        }
        Long effectiveBaseVersionId = baseVersionId != null ? baseVersionId : existing.getBaseVersionId();
        existing.updatePayload(effectiveBaseVersionId, json, digest, now);
        return toDraftView(draftRepository.save(existing));
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillValidationView validateDraft(
            long skillId, SkillDraftPayload payload, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        return validatePayload(skill, payload);
    }

    @Transactional
    public void discardDraft(long skillId, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        SkillDraftEntity draft = draftRepository.findBySkillIdAndOwnerUserId(skillId, actor.id())
                .orElseThrow(() -> new NotFoundException("SKILL_DRAFT_NOT_FOUND", "Skill draft was not found."));
        draftRepository.delete(draft);
    }

    @Transactional
    public SkillLifecycleViews.SkillVersionDetailView publishDraft(
            long skillId, String version, String expectedDigest, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        SkillDraftEntity draft = draftRepository.findBySkillIdAndOwnerUserId(skillId, actor.id())
                .orElseThrow(() -> new NotFoundException("SKILL_DRAFT_NOT_FOUND", "Skill draft was not found."));
        if (!StringUtils.hasText(expectedDigest) || !draft.getDigest().equals(expectedDigest.trim())) {
            throw draftDigestConflict();
        }
        String normalizedVersion = requireText(version, "SKILL_VERSION_REQUIRED", "Skill version is required.").trim();
        if (normalizedVersion.length() > 64 || !normalizedVersion.matches(VERSION_PATTERN)) {
            throw new ValidationException("INVALID_SKILL_VERSION", "Skill version must use semantic version format.");
        }
        SkillDraftPayload payload = readPayload(draft.getPayloadJson());
        SkillLifecycleViews.SkillValidationView validation = validatePayload(skill, payload);
        if (!validation.valid()) {
            SkillLifecycleViews.SkillValidationIssue first = validation.issues().getFirst();
            throw new ValidationException(
                    "SKILL_DRAFT_INVALID", "Skill draft is invalid: " + first.field() + ": " + first.message());
        }
        if (versionRepository.existsBySkillIdAndVersion(skillId, normalizedVersion)) {
            throw new ConflictException("SKILL_VERSION_CONFLICT", "This skill version already exists.");
        }
        String manifestJson = writeManifest(payload);
        String packageDigest = sha256Hex(manifestJson + "\n" + normalizedVersion);
        if (versionRepository.existsBySkillIdAndPackageDigest(skillId, packageDigest)) {
            throw new ConflictException(
                    "SKILL_PACKAGE_DIGEST_CONFLICT", "This package digest is already published for this skill.");
        }
        Instant now = clock.instant();
        SkillVersionEntity versionEntity = versionRepository.save(new SkillVersionEntity(
                skillId, normalizedVersion, manifestJson, packageDigest, false, now));
        saveResourcesAndDependencies(versionEntity.getId(), payload, now);
        draftRepository.delete(draft);
        return toVersionDetail(versionEntity, skill);
    }

    @Transactional
    public SkillLifecycleViews.SkillVersionDetailView activateVersion(
            long skillId, long versionId, Long expectedCurrentVersionId, LocalPrincipal actor, boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        SkillVersionEntity version = requireVersionOfSkill(versionId, skillId);
        if (version.isTrial()) {
            throw new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found.");
        }
        if (expectedCurrentVersionId != null && !Objects.equals(expectedCurrentVersionId, skill.getCurrentVersionId())) {
            throw new ConflictException(
                    "SKILL_CURRENT_VERSION_CONFLICT", "The current skill version changed since it was observed.");
        }
        skill.activateVersion(versionId, clock.instant());
        skillRepository.save(skill);
        return toVersionDetail(version, skill);
    }

    @Transactional(readOnly = true)
    public PageResult<SkillLifecycleViews.SkillVersionDetailView> listVersions(
            long skillId, int page, int size, LocalPrincipal actor, boolean ownerOnly) {
        validatePage(page, size);
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        Page<SkillVersionEntity> result = versionRepository
                .findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(skillId, PageRequest.of(page, size));
        List<SkillLifecycleViews.SkillVersionDetailView> items = result.getContent().stream()
                .map(version -> toVersionDetail(version, skill))
                .toList();
        return new PageResult<>(items, page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Optional<SkillLifecycleViews.SkillVersionDetailView> findVersion(long versionId) {
        return versionRepository.findById(versionId)
                .map(version -> toVersionDetail(version, requireSkill(version.getSkillId())));
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.SkillVersionDetailView getVersion(long versionId) {
        SkillVersionEntity version = versionRepository.findById(versionId)
                .orElseThrow(() -> new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found."));
        SkillEntity skill = requireSkill(version.getSkillId());
        return toVersionDetail(version, skill);
    }

    @Transactional
    public SkillRunView tryRunDraft(
            long skillId,
            String modelCode,
            String input,
            String clientRequestId,
            List<SkillInputValue> inputValues,
            LocalPrincipal actor,
            boolean ownerOnly) {
        SkillEntity skill = requireActiveSkill(skillId);
        requireAccess(skill, actor, ownerOnly);
        SkillDraftEntity draft = draftRepository.findBySkillIdAndOwnerUserId(skillId, actor.id())
                .orElseThrow(() -> new NotFoundException("SKILL_DRAFT_NOT_FOUND", "Skill draft was not found."));
        SkillDraftPayload payload = readPayload(draft.getPayloadJson());
        SkillLifecycleViews.SkillValidationView validation = validatePayload(skill, payload);
        if (!validation.valid()) {
            SkillLifecycleViews.SkillValidationIssue first = validation.issues().getFirst();
            throw new ValidationException(
                    "SKILL_DRAFT_INVALID", "Skill draft is invalid: " + first.field() + ": " + first.message());
        }
        String effectiveModelCode = StringUtils.hasText(modelCode) ? modelCode.trim() : payload.defaultModelCode();
        if (!StringUtils.hasText(effectiveModelCode)) {
            throw new ValidationException("SKILL_MODEL_REQUIRED", "modelCode or a draft defaultModelCode is required.");
        }
        Instant now = clock.instant();
        String manifestJson = writeManifest(payload);
        String trialVersion = "trial-" + UUID.randomUUID().toString().replace("-", "").substring(0, 16);
        String digest = sha256Hex(manifestJson + "\n" + trialVersion);
        SkillVersionEntity trial = versionRepository.save(new SkillVersionEntity(
                skillId, trialVersion, manifestJson, digest, true, now));
        saveResourcesAndDependencies(trial.getId(), payload, now);
        return skillExecutionService.complete(
                trial.getId(), effectiveModelCode, input, clientRequestId,
                inputValues == null ? List.of() : inputValues, actor);
    }

    private void saveResourcesAndDependencies(long versionId, SkillDraftPayload payload, Instant now) {
        for (SkillDraftPayload.SkillDraftResource resource : payload.resources()) {
            String content = resource.content() == null ? "" : resource.content();
            resourceRepository.save(new SkillResourceEntity(
                    versionId,
                    resource.path().trim(),
                    resource.contentType().trim(),
                    content,
                    sha256Hex(content),
                    now));
        }
        for (SkillDraftPayload.SkillDraftDependency dependency : payload.dependencies()) {
            dependencyRepository.save(new SkillDependencyEntity(
                    versionId,
                    dependency.childSkillId(),
                    dependency.childVersionId(),
                    dependency.relationKey().trim(),
                    dependency.required() == null || dependency.required(),
                    now));
        }
    }

    private SkillLifecycleViews.SkillValidationView validatePayload(SkillEntity skill, SkillDraftPayload payload) {
        List<SkillLifecycleViews.SkillValidationIssue> issues = new ArrayList<>();
        if (payload == null) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("payload", "Draft payload is required."));
            return new SkillLifecycleViews.SkillValidationView(false, issues);
        }
        if (!StringUtils.hasText(payload.systemPrompt())) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("systemPrompt", "System prompt is required."));
        } else if (payload.systemPrompt().length() > MAX_SYSTEM_PROMPT_LENGTH) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("systemPrompt", "System prompt is too long."));
        }
        if (payload.skillMarkdown() != null && payload.skillMarkdown().length() > 100_000) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("skillMarkdown", "Skill markdown is too long."));
        }
        checkSchema(issues, "inputSchemaJson", payload.inputSchemaJson());
        checkSchema(issues, "outputSchemaJson", payload.outputSchemaJson());
        if (payload.definitionJson() != null && StringUtils.hasText(payload.definitionJson())
                && !isJsonObject(payload.definitionJson())) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("definitionJson", "Definition must be a JSON object."));
        }
        if (!StringUtils.hasText(payload.defaultModelCode())) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("defaultModelCode", "Default model code is required."));
        } else {
            checkModel(issues, "defaultModelCode", payload.defaultModelCode());
        }
        List<String> selectable = payload.selectableModelCodes();
        if (selectable.size() > 20) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("selectableModelCodes", "At most 20 selectable models are allowed."));
        }
        Set<String> seenModels = new HashSet<>();
        for (String code : selectable) {
            if (!StringUtils.hasText(code)) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("selectableModelCodes", "Selectable model code must not be blank."));
                continue;
            }
            if (!seenModels.add(code.trim())) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("selectableModelCodes", "Selectable model codes must be unique."));
            }
            checkModel(issues, "selectableModelCodes", code);
        }
        if (StringUtils.hasText(payload.defaultModelCode()) && !selectable.isEmpty()
                && selectable.stream().noneMatch(code -> code != null && code.trim().equals(payload.defaultModelCode().trim()))) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue(
                    "defaultModelCode", "Default model must be one of the selectable models."));
        }
        if (payload.maxOutputTokens() == null
                || payload.maxOutputTokens() < 1 || payload.maxOutputTokens() > MAX_OUTPUT_TOKENS) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("maxOutputTokens", "maxOutputTokens must be between 1 and 1600000."));
        }
        if (payload.contextWindowTokens() == null || payload.contextWindowTokens() < MIN_CONTEXT_TOKENS
                || payload.contextWindowTokens() > MAX_CONTEXT_TOKENS) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("contextWindowTokens", "contextWindowTokens must be between 1024 and 1600000."));
        }
        if (payload.safetyMarginTokens() == null || payload.safetyMarginTokens() < 0) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("safetyMarginTokens", "safetyMarginTokens must not be negative."));
        } else if (payload.contextWindowTokens() != null
                && payload.safetyMarginTokens() >= payload.contextWindowTokens()) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue(
                    "safetyMarginTokens", "safetyMarginTokens must be smaller than contextWindowTokens."));
        }
        if (payload.resources().size() > 64) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("resources", "At most 64 resources are allowed."));
        }
        Set<String> paths = new HashSet<>();
        for (SkillDraftPayload.SkillDraftResource resource : payload.resources()) {
            if (resource == null) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("resources", "Resource item must not be null."));
                continue;
            }
            if (!StringUtils.hasText(resource.path()) || !resource.path().matches(RESOURCE_PATH_PATTERN)
                    || resource.path().contains("..")) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("resources.path", "Resource path must be a safe references/ path."));
            } else if (!paths.add(resource.path())) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("resources.path", "Resource paths must be unique."));
            }
            if (!StringUtils.hasText(resource.contentType()) || resource.contentType().length() > 128) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("resources.contentType", "Resource contentType is required."));
            }
            if (resource.content() == null || resource.content().length() > MAX_RESOURCE_CONTENT_LENGTH) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("resources.content", "Resource content is too long."));
            }
        }
        if (payload.dependencies().size() > 16) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies", "At most 16 dependencies are allowed."));
        }
        Set<String> relationKeys = new HashSet<>();
        for (SkillDraftPayload.SkillDraftDependency dependency : payload.dependencies()) {
            if (dependency == null) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies", "Dependency item must not be null."));
                continue;
            }
            if (!StringUtils.hasText(dependency.relationKey())
                    || !dependency.relationKey().matches(RELATION_KEY_PATTERN)) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies.relationKey", "Dependency relation key is invalid."));
            } else if (!relationKeys.add(dependency.relationKey())) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies.relationKey", "Dependency relation keys must be unique."));
            }
            if (dependency.childSkillId() == null || dependency.childVersionId() == null) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies", "Dependency skill and version are required."));
                continue;
            }
            if (dependency.childSkillId() == skill.getId()) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies.childSkillId", "A skill cannot depend on itself."));
                continue;
            }
            SkillEntity child = skillRepository.findById(dependency.childSkillId()).orElse(null);
            if (child == null || child.getDeletedAt() != null) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies.childSkillId", "Dependency skill was not found."));
                continue;
            }
            SkillVersionEntity childVersion = versionRepository.findById(dependency.childVersionId()).orElse(null);
            if (childVersion == null || childVersion.getSkillId() != child.getId() || childVersion.isTrial()) {
                issues.add(new SkillLifecycleViews.SkillValidationIssue("dependencies.childVersionId", "Dependency version was not found for the dependency skill."));
            }
        }
        return new SkillLifecycleViews.SkillValidationView(issues.isEmpty(), issues);
    }

    private void checkSchema(List<SkillLifecycleViews.SkillValidationIssue> issues, String field, String schema) {
        if (!StringUtils.hasText(schema)) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue(field, "Schema JSON is required."));
        } else if (schema.length() > MAX_SCHEMA_LENGTH || !isJsonObject(schema)) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue(field, "Schema must be a JSON object up to 100000 characters."));
        }
    }

    private void checkModel(List<SkillLifecycleViews.SkillValidationIssue> issues, String field, String code) {
        if (code.length() > 128) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue(field, "Model code is too long."));
            return;
        }
        boolean available = modelCatalogService.isAvailableModel("TEXT", code);
        if (!available) {
            issues.add(new SkillLifecycleViews.SkillValidationIssue(field, "Text model is not available: " + code));
        }
    }

    private SkillLifecycleViews.SkillDraftView toDraftView(SkillDraftEntity draft) {
        return new SkillLifecycleViews.SkillDraftView(
                draft.getId(),
                draft.getSkillId(),
                draft.getBaseVersionId(),
                true,
                draft.getDigest(),
                draft.getCreatedAt(),
                draft.getUpdatedAt(),
                readPayload(draft.getPayloadJson()));
    }

    private SkillLifecycleViews.SkillAdminView toAdminView(SkillEntity skill) {
        List<SkillLifecycleViews.SkillVersionDetailView> versions = versionRepository
                .findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(skill.getId()).stream()
                .map(version -> toVersionDetail(version, skill))
                .toList();
        return new SkillLifecycleViews.SkillAdminView(
                skill.getId(), skill.getCode(), skill.getName(), skill.getDescription(),
                skill.getCapabilityDescription(), skill.getIconUrl(), skill.getStatus(),
                skill.getVisibility(), skill.getInvocationScope(), skill.getOwnerUserId(),
                skill.getCurrentVersionId(), skill.getCoverUrl(), skill.getCoverAltText(),
                skill.getCoverWidth(), skill.getCoverHeight(), skill.getModerationReason(),
                skill.getDeletedAt(), skill.getCreatedAt(), skill.getUpdatedAt(), versions);
    }

    private SkillLifecycleViews.SkillVersionDetailView toVersionDetail(SkillVersionEntity version, SkillEntity skill) {
        List<SkillLifecycleViews.SkillDependencyView> dependencies = dependencyRepository
                .findBySkillVersionIdOrderByRelationKeyAscIdAsc(version.getId()).stream()
                .map(dependency -> {
                    SkillEntity child = skillRepository.findById(dependency.getChildSkillId()).orElse(null);
                    SkillVersionEntity childVersion = versionRepository.findById(dependency.getChildVersionId()).orElse(null);
                    return new SkillLifecycleViews.SkillDependencyView(
                            dependency.getId(),
                            dependency.getChildSkillId(),
                            child == null ? null : child.getCode(),
                            child == null ? null : child.getName(),
                            dependency.getChildVersionId(),
                            childVersion == null ? null : childVersion.getVersion(),
                            dependency.getRelationKey(),
                            dependency.isRequiredFlag());
                })
                .toList();
        List<SkillResourceView> resources = resourceRepository
                .findBySkillVersionIdOrderByPathAscIdAsc(version.getId()).stream()
                .map(SkillLifecycleService::toResourceView)
                .toList();
        return new SkillLifecycleViews.SkillVersionDetailView(
                version.getId(), version.getSkillId(), version.getVersion(), version.getManifestJson(),
                version.getPackageDigest(), version.isTrial(),
                Objects.equals(skill.getCurrentVersionId(), version.getId()),
                version.getCreatedAt(), dependencies, resources);
    }

    private SkillLifecycleViews.SkillOptionView toSkillOption(SkillEntity skill) {
        List<SkillLifecycleViews.SkillOptionVersionView> versions = versionRepository
                .findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(skill.getId()).stream()
                .map(version -> new SkillLifecycleViews.SkillOptionVersionView(
                        version.getId(), version.getVersion(), version.getPackageDigest(),
                        Objects.equals(skill.getCurrentVersionId(), version.getId())))
                .toList();
        return new SkillLifecycleViews.SkillOptionView(
                skill.getId(), skill.getCode(), skill.getName(), skill.getDescription(),
                skill.getVisibility(), skill.getStatus(), skill.getCurrentVersionId(), versions);
    }

    private SkillDraftPayload payloadFromVersion(SkillVersionEntity version) {
        JsonNode root = readTreeOrNull(version.getManifestJson());
        if (root == null || !root.isObject()) {
            return emptyPayload();
        }
        String systemPrompt = textField(root, "systemPrompt");
        if (!StringUtils.hasText(systemPrompt)) {
            systemPrompt = textField(root, "instructions");
        }
        List<String> selectable = textList(root.get("selectableModelCodes"));
        List<SkillDraftPayload.SkillDraftResource> resources = resourceRepository
                .findBySkillVersionIdOrderByPathAscIdAsc(version.getId()).stream()
                .map(resource -> new SkillDraftPayload.SkillDraftResource(
                        resource.getPath(), resource.getContentType(), resource.getContent()))
                .toList();
        List<SkillDraftPayload.SkillDraftDependency> dependencies = dependencyRepository
                .findBySkillVersionIdOrderByRelationKeyAscIdAsc(version.getId()).stream()
                .map(dependency -> new SkillDraftPayload.SkillDraftDependency(
                        dependency.getRelationKey(), dependency.getChildSkillId(),
                        dependency.getChildVersionId(), dependency.isRequiredFlag()))
                .toList();
        return new SkillDraftPayload(
                systemPrompt,
                textField(root, "skillMarkdown"),
                textField(root, "inputSchemaJson"),
                textField(root, "outputSchemaJson"),
                textField(root, "defaultModelCode"),
                selectable,
                intField(root, "maxOutputTokens"),
                intField(root, "contextWindowTokens"),
                intField(root, "safetyMarginTokens"),
                textField(root, "definitionJson"),
                resources,
                dependencies);
    }

    private String writeManifest(SkillDraftPayload payload) {
        ObjectNode root = objectMapper.createObjectNode();
        root.put("systemPrompt", payload.systemPrompt());
        root.put("instructions", payload.systemPrompt());
        root.put("skillMarkdown", payload.skillMarkdown() == null ? "" : payload.skillMarkdown());
        root.put("inputSchemaJson", payload.inputSchemaJson());
        root.put("outputSchemaJson", payload.outputSchemaJson());
        root.put("defaultModelCode", payload.defaultModelCode());
        ArrayNode selectable = root.putArray("selectableModelCodes");
        payload.selectableModelCodes().forEach(selectable::add);
        root.put("maxOutputTokens", payload.maxOutputTokens());
        root.put("contextWindowTokens", payload.contextWindowTokens());
        root.put("safetyMarginTokens", payload.safetyMarginTokens());
        root.put("definitionJson", payload.definitionJson());
        ArrayNode requiredInputs = root.putArray("requiredInputs");
        JsonNode schema = readTreeOrNull(payload.inputSchemaJson());
        if (schema != null && schema.isObject()) {
            JsonNode required = schema.get("required");
            if (required != null && required.isArray()) {
                for (JsonNode field : required) {
                    if (field.isString() && StringUtils.hasText(field.stringValue())) {
                        ObjectNode input = requiredInputs.addObject();
                        input.put("name", field.stringValue());
                        input.put("required", true);
                    }
                }
            }
        }
        try {
            return objectMapper.writeValueAsString(root);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Skill manifest could not be serialized.", exception);
        }
    }

    private SkillDraftPayload emptyPayload() {
        return new SkillDraftPayload(
                "", "", "{\"type\":\"object\"}", "{\"type\":\"object\"}",
                null, List.of(), 4096, 8192, 1024, null, List.of(), List.of());
    }

    private SkillDraftPayload readPayload(String json) {
        try {
            return objectMapper.readValue(json, SkillDraftPayload.class);
        } catch (JacksonException exception) {
            throw new IllegalStateException("Stored skill draft payload is not valid JSON.", exception);
        }
    }

    private String writePayload(SkillDraftPayload payload) {
        try {
            return objectMapper.writeValueAsString(payload);
        } catch (JacksonException exception) {
            throw new IllegalArgumentException("Skill draft payload could not be serialized.", exception);
        }
    }

    private SkillEntity requireSkill(long skillId) {
        return skillRepository.findById(skillId)
                .orElseThrow(() -> new NotFoundException("SKILL_NOT_FOUND", "Skill was not found."));
    }

    private SkillEntity requireActiveSkill(long skillId) {
        SkillEntity skill = requireSkill(skillId);
        if (skill.getDeletedAt() != null) {
            throw new NotFoundException("SKILL_NOT_FOUND", "Skill was not found.");
        }
        return skill;
    }

    private SkillVersionEntity requireVersionOfSkill(long versionId, long skillId) {
        return versionRepository.findByIdAndSkillId(versionId, skillId)
                .orElseThrow(() -> new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found."));
    }

    private void requireAccess(SkillEntity skill, LocalPrincipal actor, boolean ownerOnly) {
        if (ownerOnly && !Objects.equals(skill.getOwnerUserId(), actor.id())) {
            throw new ForbiddenException("SKILL_ACCESS_DENIED", "You do not have access to this skill.");
        }
    }

    private SkillPublicationSettingEntity currentSetting() {
        return publicationSettingRepository.findFirstByOrderByIdAsc()
                .orElseGet(() -> publicationSettingRepository.save(
                        new SkillPublicationSettingEntity(true, null, clock.instant())));
    }

    private static SkillResourceView toResourceView(SkillResourceEntity resource) {
        return new SkillResourceView(
                resource.getId(), resource.getPath(), resource.getContentType(),
                resource.getContent().length(), resource.getSha256(), resource.getCreatedAt());
    }

    private static SkillLifecycleViews.SkillPublicationSettingsView toSettingView(SkillPublicationSettingEntity setting) {
        return new SkillLifecycleViews.SkillPublicationSettingsView(
                setting.isAllowUserPublicSkills(), setting.getUpdatedAt(), setting.getUpdatedByUserId());
    }

    private static SkillLifecycleViews.SkillModelOption toModelOption(AvailableModelView model) {
        return new SkillLifecycleViews.SkillModelOption(
                model.modelCode(), model.displayName(), model.capability(), model.unitCost(),
                model.providerCode(), model.providerDisplayName(), model.protocol());
    }

    private static ConflictException draftDigestConflict() {
        return new ConflictException(
                "SKILL_DRAFT_DIGEST_CONFLICT", "The skill draft changed since its digest was observed.");
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String requireText(String value, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        return value;
    }

    private static String requireLength(String value, String message, int maxLength) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException("INVALID_SKILL_REQUEST", message);
        }
        String trimmed = value.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException("INVALID_SKILL_REQUEST", message);
        }
        return trimmed;
    }

    private static String optionalText(String value, int maxLength, String code, String message) {
        if (value == null) {
            return null;
        }
        if (value.length() > maxLength) {
            throw new ValidationException(code, message);
        }
        return value;
    }

    private static String optionalUrl(String value, String code, String message) {
        return optionalText(value, 1024, code, message);
    }

    private static String normalizeChoice(String value, Set<String> allowed, String code, String message) {
        if (!StringUtils.hasText(value)) {
            throw new ValidationException(code, message);
        }
        String normalized = value.trim().toUpperCase();
        if (!allowed.contains(normalized)) {
            throw new ValidationException(code, message);
        }
        return normalized;
    }

    private boolean isJsonObject(String value) {
        JsonNode node = readTreeOrNull(value);
        return node != null && node.isObject();
    }

    private JsonNode readTreeOrNull(String value) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        try {
            return objectMapper.readTree(value);
        } catch (JacksonException exception) {
            return null;
        }
    }

    private static String textField(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value != null && value.isString() ? value.stringValue() : null;
    }

    private static Integer intField(JsonNode root, String field) {
        JsonNode value = root.get(field);
        return value != null && value.isNumber() ? value.intValue() : null;
    }

    private static List<String> textList(JsonNode node) {
        if (node == null || !node.isArray()) {
            return List.of();
        }
        List<String> result = new ArrayList<>();
        for (JsonNode item : node) {
            if (item.isString()) {
                result.add(item.stringValue());
            }
        }
        return result;
    }

    private static String sha256Hex(String value) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(value.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 is not available.", exception);
        }
    }
}
