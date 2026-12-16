package com.righthand.skill.service;

import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.skill.infrastructure.persistence.SkillEntity;
import com.righthand.skill.infrastructure.persistence.SkillRepository;
import com.righthand.skill.infrastructure.persistence.SkillVersionEntity;
import com.righthand.skill.infrastructure.persistence.SkillVersionRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import tools.jackson.core.JacksonException;
import tools.jackson.databind.DeserializationFeature;
import tools.jackson.databind.ObjectMapper;

@Service
public class SkillService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final String STATUS_PUBLISHED = "PUBLISHED";

    private final SkillRepository skillRepository;
    private final SkillVersionRepository versionRepository;
    private final ObjectMapper objectMapper;
    private final Clock clock;

    public SkillService(
            SkillRepository skillRepository,
            SkillVersionRepository versionRepository,
            ObjectMapper objectMapper,
            Clock clock) {
        this.skillRepository = skillRepository;
        this.versionRepository = versionRepository;
        this.objectMapper = objectMapper;
        this.clock = clock;
    }

    @Transactional
    public SkillDetailView createSkill(String code, String name, String description, LocalPrincipal actor) {
        String normalizedCode = code.trim();
        if (skillRepository.existsByCode(normalizedCode)) {
            throw new ConflictException("SKILL_CODE_CONFLICT", "A skill with this code already exists.");
        }
        Instant now = clock.instant();
        SkillEntity skill = skillRepository.save(new SkillEntity(
                normalizedCode,
                name.trim(),
                description,
                STATUS_PUBLISHED,
                actor.id(),
                now));
        return toDetailView(skill, List.of());
    }

    @Transactional(readOnly = true)
    public PageResult<SkillView> listSkills(int page, int size) {
        validatePage(page, size);
        Page<SkillEntity> result = skillRepository.findAllByOrderByIdDesc(PageRequest.of(page, size));
        return new PageResult<>(
                result.stream().map(SkillService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SkillDetailView getSkill(long skillId) {
        SkillEntity skill = requireSkill(skillId);
        return toDetailView(skill, loadVersions(skillId));
    }

    @Transactional
    public SkillDetailView publishVersion(
            long skillId, String version, String manifestJson, String packageDigest) {
        SkillEntity skill = skillRepository.findByIdForUpdate(skillId)
                .orElseThrow(() -> new NotFoundException("SKILL_NOT_FOUND", "Skill was not found."));
        validateManifestJson(manifestJson);
        String normalizedVersion = version.trim();
        String normalizedDigest = packageDigest.toLowerCase(Locale.ROOT);
        if (versionRepository.existsBySkillIdAndVersion(skillId, normalizedVersion)) {
            throw new ConflictException("SKILL_VERSION_CONFLICT", "This skill version already exists.");
        }
        if (versionRepository.existsBySkillIdAndPackageDigest(skillId, normalizedDigest)) {
            throw new ConflictException(
                    "SKILL_PACKAGE_DIGEST_CONFLICT",
                    "This package digest is already published for this skill.");
        }
        Instant now = clock.instant();
        versionRepository.save(new SkillVersionEntity(
                skillId, normalizedVersion, manifestJson, normalizedDigest, now));
        return toDetailView(skill, loadVersions(skillId));
    }

    private SkillEntity requireSkill(long skillId) {
        return skillRepository.findById(skillId)
                .orElseThrow(() -> new NotFoundException("SKILL_NOT_FOUND", "Skill was not found."));
    }

    private List<SkillVersionView> loadVersions(long skillId) {
        return versionRepository.findBySkillIdAndTrialFalseOrderByCreatedAtDescIdDesc(skillId).stream()
                .map(SkillService::toVersionView)
                .toList();
    }

    private void validateManifestJson(String manifestJson) {
        try {
            objectMapper.reader()
                    .with(DeserializationFeature.FAIL_ON_TRAILING_TOKENS)
                    .readTree(manifestJson);
        } catch (JacksonException exception) {
            throw new ValidationException("INVALID_MANIFEST_JSON", "manifestJson must be valid JSON.");
        }
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static SkillView toView(SkillEntity skill) {
        return new SkillView(
                skill.getId(),
                skill.getCode(),
                skill.getName(),
                skill.getDescription(),
                skill.getStatus(),
                skill.getOwnerUserId(),
                skill.getCreatedAt(),
                skill.getUpdatedAt());
    }

    private static SkillDetailView toDetailView(SkillEntity skill, List<SkillVersionView> versions) {
        return new SkillDetailView(
                skill.getId(),
                skill.getCode(),
                skill.getName(),
                skill.getDescription(),
                skill.getStatus(),
                skill.getOwnerUserId(),
                skill.getCreatedAt(),
                skill.getUpdatedAt(),
                versions);
    }

    private static SkillVersionView toVersionView(SkillVersionEntity version) {
        return new SkillVersionView(
                version.getId(),
                version.getVersion(),
                version.getManifestJson(),
                version.getPackageDigest(),
                version.getCreatedAt());
    }
}
