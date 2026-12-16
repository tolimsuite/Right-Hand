package com.righthand.skill.service;

import com.righthand.communal.page.PageResult;
import com.righthand.skill.infrastructure.persistence.SkillResourceEntity;
import com.righthand.skill.infrastructure.persistence.SkillResourceRepository;
import com.righthand.skill.infrastructure.persistence.SkillVersionRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;
import java.security.NoSuchAlgorithmException;
import java.time.Clock;
import java.time.Instant;
import java.util.HexFormat;
import java.util.List;
import org.springframework.dao.DataIntegrityViolationException;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class SkillResourceService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_PATH_LENGTH = 512;

    private final SkillVersionRepository versionRepository;
    private final SkillResourceRepository resourceRepository;
    private final Clock clock;

    public SkillResourceService(
            SkillVersionRepository versionRepository,
            SkillResourceRepository resourceRepository,
            Clock clock) {
        this.versionRepository = versionRepository;
        this.resourceRepository = resourceRepository;
        this.clock = clock;
    }

    @Transactional
    public SkillResourceView createResource(long versionId, String path, String contentType, String content) {
        requireVersion(versionId);
        validatePath(path);
        if (resourceRepository.existsBySkillVersionIdAndPath(versionId, path)) {
            throw conflict();
        }
        String sha256 = sha256Hex(content);
        SkillResourceEntity resource;
        try {
            resource = resourceRepository.saveAndFlush(new SkillResourceEntity(
                    versionId, path, contentType.trim(), content, sha256, clock.instant()));
        } catch (DataIntegrityViolationException exception) {
            throw conflict();
        }
        return toView(resource);
    }

    @Transactional(readOnly = true)
    public PageResult<SkillResourceView> listResources(long versionId, int page, int size) {
        validatePage(page, size);
        requireVersion(versionId);
        Page<SkillResourceEntity> resources = resourceRepository
                .findBySkillVersionIdOrderByPathAscIdAsc(versionId, PageRequest.of(page, size));
        List<SkillResourceView> items = resources.getContent().stream().map(SkillResourceService::toView).toList();
        return new PageResult<>(items, page, size, resources.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SkillResourceDetailView getResource(long versionId, long resourceId) {
        requireVersion(versionId);
        SkillResourceEntity resource = resourceRepository.findByIdAndSkillVersionId(resourceId, versionId)
                .orElseThrow(SkillResourceService::notFound);
        return toDetailView(resource);
    }

    @Transactional
    public void deleteResource(long versionId, long resourceId) {
        requireVersion(versionId);
        SkillResourceEntity resource = resourceRepository.findByIdAndSkillVersionId(resourceId, versionId)
                .orElseThrow(SkillResourceService::notFound);
        resourceRepository.delete(resource);
    }

    private void requireVersion(long versionId) {
        if (!versionRepository.existsById(versionId)) {
            throw new NotFoundException("SKILL_VERSION_NOT_FOUND", "Skill version was not found.");
        }
    }

    private static void validatePath(String path) {
        if (!StringUtils.hasText(path) || path.length() > MAX_PATH_LENGTH) {
            throw invalidPath();
        }
        if (path.startsWith("/") || path.indexOf('\\') >= 0) {
            throw invalidPath();
        }
        if (path.length() >= 2 && Character.isLetter(path.charAt(0)) && path.charAt(1) == ':') {
            throw invalidPath();
        }
        for (int index = 0; index < path.length(); index++) {
            char character = path.charAt(index);
            if (character < 0x20 || character == 0x7f) {
                throw invalidPath();
            }
        }
        String[] segments = path.split("/", -1);
        for (String segment : segments) {
            if (segment.isEmpty() || ".".equals(segment) || "..".equals(segment)) {
                throw invalidPath();
            }
        }
    }

    private static ValidationException invalidPath() {
        return new ValidationException(
                "INVALID_SKILL_RESOURCE_PATH",
                "Resource path must be a safe relative path without empty, '.', or '..' segments, "
                        + "backslashes, or control characters, and must not exceed 512 characters.");
    }

    private static ConflictException conflict() {
        return new ConflictException(
                "SKILL_RESOURCE_CONFLICT", "A resource with this path already exists for this skill version.");
    }

    private static NotFoundException notFound() {
        return new NotFoundException("SKILL_RESOURCE_NOT_FOUND", "Skill resource was not found.");
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static String sha256Hex(String content) {
        try {
            MessageDigest digest = MessageDigest.getInstance("SHA-256");
            return HexFormat.of().formatHex(digest.digest(content.getBytes(StandardCharsets.UTF_8)));
        } catch (NoSuchAlgorithmException exception) {
            throw new IllegalStateException("SHA-256 digest is unavailable.", exception);
        }
    }

    private static SkillResourceView toView(SkillResourceEntity resource) {
        return new SkillResourceView(
                resource.getId(),
                resource.getPath(),
                resource.getContentType(),
                resource.getContent().length(),
                resource.getSha256(),
                resource.getCreatedAt());
    }

    private static SkillResourceDetailView toDetailView(SkillResourceEntity resource) {
        return new SkillResourceDetailView(
                resource.getId(),
                resource.getPath(),
                resource.getContentType(),
                resource.getContent().length(),
                resource.getSha256(),
                resource.getContent(),
                resource.getCreatedAt());
    }
}
