package com.righthand.admin.service;

import com.righthand.admin.infrastructure.persistence.AdminContentReviewEntity;
import com.righthand.admin.infrastructure.persistence.AdminContentReviewRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.studio.service.StudioService;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AdminContentReviewService {
    private static final Set<String> TARGET_TYPES = Set.of("STUDIO_WORK", "STUDIO_EPISODE");
    private static final Set<String> STATUSES = Set.of("PENDING", "APPROVED", "REJECTED");

    private final AdminContentReviewRepository repository;
    private final StudioService studioService;
    private final Clock clock;

    public AdminContentReviewService(
            AdminContentReviewRepository repository, StudioService studioService, Clock clock) {
        this.repository = repository;
        this.studioService = studioService;
        this.clock = clock;
    }

    @Transactional
    public ContentReviewView submit(String targetType, long targetId, String note, LocalPrincipal actor) {
        String normalizedType = normalizeTargetType(targetType);
        if (targetId < 1) {
            throw new ValidationException("INVALID_CONTENT_REVIEW_TARGET", "Target id must be positive.");
        }
        requireTargetAccess(normalizedType, targetId, actor);
        String normalizedNote = normalizeNote(note, 1000, "note");
        if (repository.findFirstByTargetTypeAndTargetIdAndStatusOrderByIdDesc(
                normalizedType, targetId, "PENDING").isPresent()) {
            throw new ConflictException("CONTENT_REVIEW_ALREADY_PENDING", "A pending review already exists for this target.");
        }
        Instant now = clock.instant();
        AdminContentReviewEntity entity = repository.save(
                new AdminContentReviewEntity(normalizedType, targetId, actor.id(), normalizedNote, now));
        return toView(entity);
    }

    @Transactional(readOnly = true)
    public PageResult<ContentReviewView> listMine(long ownerUserId, int page, int size) {
        Pageable pageable = AdminPaging.validate(page, size);
        Page<AdminContentReviewEntity> result =
                repository.findByOwnerUserIdOrderBySubmittedAtDescIdDesc(ownerUserId, pageable);
        return toPage(result, page, size);
    }

    @Transactional(readOnly = true)
    public PageResult<ContentReviewView> list(String status, int page, int size) {
        Pageable pageable = AdminPaging.validate(page, size);
        Page<AdminContentReviewEntity> result;
        if (StringUtils.hasText(status)) {
            String normalizedStatus = status.trim().toUpperCase();
            if (!STATUSES.contains(normalizedStatus)) {
                throw new ValidationException("INVALID_CONTENT_REVIEW_STATUS", "Unknown content review status.");
            }
            result = repository.findByStatusOrderBySubmittedAtAscIdAsc(normalizedStatus, pageable);
        } else {
            result = repository.findAllByOrderBySubmittedAtDescIdDesc(pageable);
        }
        return toPage(result, page, size);
    }

    @Transactional(readOnly = true)
    public ContentReviewView get(long reviewId) {
        return toView(require(reviewId));
    }

    @Transactional
    public ContentReviewView decide(long reviewId, String decision, String decisionNote, long reviewerUserId) {
        String normalizedDecision = decision == null ? "" : decision.trim().toUpperCase();
        if (!normalizedDecision.equals("APPROVED") && !normalizedDecision.equals("REJECTED")) {
            throw new ValidationException("INVALID_CONTENT_REVIEW_DECISION", "Decision must be APPROVED or REJECTED.");
        }
        AdminContentReviewEntity entity = require(reviewId);
        if (!entity.getStatus().equals("PENDING")) {
            throw new ConflictException("CONTENT_REVIEW_ALREADY_DECIDED", "Content review has already been decided.");
        }
        entity.decide(normalizedDecision, normalizeNote(decisionNote, 1000, "decisionNote"), reviewerUserId, clock.instant());
        return toView(repository.save(entity));
    }

    private void requireTargetAccess(String targetType, long targetId, LocalPrincipal actor) {
        if (targetType.equals("STUDIO_WORK")) {
            studioService.getWork(targetId, actor);
        } else {
            studioService.getEpisode(targetId, actor);
        }
    }

    private AdminContentReviewEntity require(long reviewId) {
        return repository.findById(reviewId)
                .orElseThrow(() -> new NotFoundException("CONTENT_REVIEW_NOT_FOUND", "Content review was not found."));
    }

    private static String normalizeTargetType(String targetType) {
        if (!StringUtils.hasText(targetType)) {
            throw new ValidationException("INVALID_CONTENT_REVIEW_TARGET_TYPE", "Target type is required.");
        }
        String normalized = targetType.trim().toUpperCase();
        if (!TARGET_TYPES.contains(normalized)) {
            throw new ValidationException("INVALID_CONTENT_REVIEW_TARGET_TYPE", "Target type must be STUDIO_WORK or STUDIO_EPISODE.");
        }
        return normalized;
    }

    private static String normalizeNote(String note, int maxLength, String field) {
        if (!StringUtils.hasText(note)) {
            return null;
        }
        String trimmed = note.trim();
        if (trimmed.length() > maxLength) {
            throw new ValidationException("INVALID_CONTENT_REVIEW_" + field.toUpperCase(), field + " is too long.");
        }
        return trimmed;
    }

    private static PageResult<ContentReviewView> toPage(
            Page<AdminContentReviewEntity> result, int page, int size) {
        return new PageResult<>(result.getContent().stream().map(AdminContentReviewService::toView).toList(),
                page, size, result.getTotalElements());
    }

    private static ContentReviewView toView(AdminContentReviewEntity entity) {
        return new ContentReviewView(
                entity.getId(), entity.getTargetType(), entity.getTargetId(), entity.getOwnerUserId(),
                entity.getStatus(), entity.getNote(), entity.getDecisionNote(), entity.getReviewerUserId(),
                entity.getSubmittedAt(), entity.getReviewedAt(), entity.getUpdatedAt());
    }

    public record ContentReviewView(
            Long id, String targetType, long targetId, long ownerUserId, String status, String note,
            String decisionNote, Long reviewerUserId, Instant submittedAt, Instant reviewedAt, Instant updatedAt) {
    }
}
