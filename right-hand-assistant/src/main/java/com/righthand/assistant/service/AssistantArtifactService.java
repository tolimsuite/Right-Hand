package com.righthand.assistant.service;

import com.righthand.assistant.infrastructure.persistence.AssistantArtifactAdoptionEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactAdoptionRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactReviewEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactReviewRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactSourceEntity;
import com.righthand.assistant.infrastructure.persistence.AssistantArtifactSourceRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantRunRepository;
import com.righthand.assistant.infrastructure.persistence.AssistantSessionEntity;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;
import tools.jackson.databind.JsonNode;

@Service
public class AssistantArtifactService {
    private static final Set<String> REVIEW_STATUSES =
            Set.of("PENDING", "APPROVED", "REJECTED", "CHANGES_REQUESTED");
    private static final Set<String> COVERAGE_STATUSES = Set.of("COVERED", "PARTIAL", "UNCOVERED");
    private static final List<String> SUPPORTED_TARGET_KINDS =
            List.of("CANVAS_NODE", "CANVAS_PROJECT", "STUDIO_DOCUMENT", "STUDIO_WORK", "PROJECT");
    private static final int MAX_CONTENT_LENGTH = 200_000;
    private static final int MAX_JSON_LENGTH = 100_000;

    private final AssistantAccessService access;
    private final AssistantArtifactRepository artifactRepository;
    private final AssistantArtifactReviewRepository reviewRepository;
    private final AssistantArtifactSourceRepository sourceRepository;
    private final AssistantArtifactAdoptionRepository adoptionRepository;
    private final AssistantRunRepository runRepository;
    private final Clock clock;

    public AssistantArtifactService(
            AssistantAccessService access,
            AssistantArtifactRepository artifactRepository,
            AssistantArtifactReviewRepository reviewRepository,
            AssistantArtifactSourceRepository sourceRepository,
            AssistantArtifactAdoptionRepository adoptionRepository,
            AssistantRunRepository runRepository,
            Clock clock) {
        this.access = access;
        this.artifactRepository = artifactRepository;
        this.reviewRepository = reviewRepository;
        this.sourceRepository = sourceRepository;
        this.adoptionRepository = adoptionRepository;
        this.runRepository = runRepository;
        this.clock = clock;
    }

    @Transactional
    public ArtifactView create(
            long sessionId,
            String title,
            String kind,
            String mimeType,
            String content,
            JsonNode media,
            String seriesKey,
            Integer episodeIndex,
            Long runId,
            LocalPrincipal actor) {
        if (!StringUtils.hasText(title) || title.trim().length() > 300) {
            throw new ValidationException(
                    "INVALID_ARTIFACT_TITLE", "Artifact title must be between 1 and 300 characters.");
        }
        if (!StringUtils.hasText(kind) || kind.trim().length() > 32) {
            throw new ValidationException(
                    "INVALID_ARTIFACT_KIND", "Artifact kind must be between 1 and 32 characters.");
        }
        String normalizedKind = kind.trim().toUpperCase(Locale.ROOT);
        String normalizedMimeType = StringUtils.hasText(mimeType) ? mimeType.trim() : "text/plain";
        if (normalizedMimeType.length() > 128) {
            throw new ValidationException(
                    "INVALID_ARTIFACT_MIME_TYPE", "Artifact mimeType must not exceed 128 characters.");
        }
        String normalizedContent = content == null ? "" : content;
        if (normalizedContent.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_ARTIFACT_CONTENT", "Artifact content must not exceed 200000 characters.");
        }
        access.validateJsonSize(media, "media", MAX_JSON_LENGTH);
        String normalizedSeriesKey = access.validateOptionalText(seriesKey, "seriesKey", 128);
        if (episodeIndex != null && episodeIndex < 0) {
            throw new ValidationException("INVALID_EPISODE_INDEX", "episodeIndex must not be negative.");
        }
        AssistantSessionEntity session = access.requireSession(sessionId, actor);
        if (runId != null) {
            runRepository.findByIdAndSessionId(runId, sessionId)
                    .orElseThrow(() -> new NotFoundException(
                            "ASSISTANT_RUN_NOT_FOUND", "Assistant run was not found."));
        }
        Instant now = clock.instant();
        String mediaJson = media == null ? null : access.writeJson(media);
        AssistantArtifactEntity artifact = artifactRepository.save(new AssistantArtifactEntity(
                sessionId,
                session.getOwnerUserId(),
                runId,
                title.trim(),
                normalizedKind,
                normalizedMimeType,
                normalizedContent,
                mediaJson,
                AssistantAccessService.sha256Hex(normalizedContent),
                normalizedSeriesKey,
                episodeIndex,
                now));
        access.recordEvent(
                session,
                runId,
                "ARTIFACT_CREATED",
                Map.of("artifactId", artifact.getId(), "kind", normalizedKind));
        return toArtifactView(artifact);
    }

    @Transactional(readOnly = true)
    public ArtifactView get(long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        return toArtifactView(artifact);
    }

    @Transactional(readOnly = true)
    public PageResult<ArtifactView> list(
            long sessionId, String kind, int page, int size, LocalPrincipal actor) {
        access.requireSession(sessionId, actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantArtifactEntity> artifacts;
        if (StringUtils.hasText(kind)) {
            artifacts = artifactRepository.findBySessionIdAndKindOrderByIdDesc(
                    sessionId, kind.trim().toUpperCase(Locale.ROOT), PageRequest.of(page, size));
        } else {
            artifacts = artifactRepository.findBySessionIdOrderByIdDesc(sessionId, PageRequest.of(page, size));
        }
        return new PageResult<>(
                artifacts.getContent().stream().map(this::toArtifactView).toList(),
                page,
                size,
                artifacts.getTotalElements());
    }

    @Transactional(readOnly = true)
    public ArtifactMediaView media(long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        return new ArtifactMediaView(
                artifact.getId(), artifact.getMimeType(), access.readJson(artifact.getMediaJson()));
    }

    @Transactional(readOnly = true)
    public ArtifactContentView content(long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        return new ArtifactContentView(
                artifact.getId(),
                artifact.getMimeType(),
                artifact.getContent(),
                artifact.getContentHash(),
                artifact.getContent().length());
    }

    @Transactional
    public ReviewView addReview(
            long artifactId, String status, Integer rating, String comment, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        AssistantSessionEntity session = access.requireSession(artifact.getSessionId(), actor);
        String normalizedStatus = requireReviewStatus(status);
        if (rating != null && (rating < 1 || rating > 5)) {
            throw new ValidationException("INVALID_REVIEW_RATING", "Review rating must be between 1 and 5.");
        }
        String normalizedComment = comment == null ? null : comment.trim();
        if (normalizedComment != null && normalizedComment.length() > 2000) {
            throw new ValidationException(
                    "INVALID_REVIEW_COMMENT", "Review comment must not exceed 2000 characters.");
        }
        Instant now = clock.instant();
        AssistantArtifactReviewEntity review = reviewRepository.save(new AssistantArtifactReviewEntity(
                artifactId,
                artifact.getSessionId(),
                artifact.getOwnerUserId(),
                normalizedStatus,
                rating,
                normalizedComment,
                now));
        artifact.markReviewStatus(normalizedStatus, now);
        artifactRepository.save(artifact);
        access.recordEvent(
                session,
                artifact.getRunId(),
                "ARTIFACT_REVIEWED",
                Map.of("artifactId", artifactId, "reviewId", review.getId(), "status", normalizedStatus));
        return toReviewView(review);
    }

    @Transactional(readOnly = true)
    public PageResult<ReviewView> listReviews(
            long artifactId, int page, int size, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantArtifactReviewEntity> reviews =
                reviewRepository.findByArtifactIdOrderByIdDesc(artifactId, PageRequest.of(page, size));
        return new PageResult<>(
                reviews.getContent().stream().map(AssistantArtifactService::toReviewView).toList(),
                page,
                size,
                reviews.getTotalElements());
    }

    @Transactional
    public SourceView addSource(
            long artifactId,
            String title,
            String locator,
            String content,
            String coverageStatus,
            Integer startOffset,
            Integer endOffset,
            LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        AssistantSessionEntity session = access.requireSession(artifact.getSessionId(), actor);
        if (!StringUtils.hasText(locator) || locator.trim().length() > 1000) {
            throw new ValidationException(
                    "INVALID_SOURCE_LOCATOR", "Source locator must be between 1 and 1000 characters.");
        }
        if (!StringUtils.hasText(content) || content.length() > MAX_CONTENT_LENGTH) {
            throw new ValidationException(
                    "INVALID_SOURCE_CONTENT", "Source content must be between 1 and 200000 characters.");
        }
        String normalizedCoverage = StringUtils.hasText(coverageStatus)
                ? coverageStatus.trim().toUpperCase(Locale.ROOT)
                : "UNCOVERED";
        if (!COVERAGE_STATUSES.contains(normalizedCoverage)) {
            throw new ValidationException(
                    "INVALID_COVERAGE_STATUS", "coverageStatus must be COVERED, PARTIAL or UNCOVERED.");
        }
        if ((startOffset != null && startOffset < 0) || (endOffset != null && endOffset < 0)) {
            throw new ValidationException(
                    "INVALID_SOURCE_OFFSET", "Source offsets must not be negative.");
        }
        if (startOffset != null && endOffset != null && endOffset < startOffset) {
            throw new ValidationException(
                    "INVALID_SOURCE_OFFSET", "endOffset must not be less than startOffset.");
        }
        String normalizedTitle = access.validateOptionalText(title, "sourceTitle", 300);
        Instant now = clock.instant();
        AssistantArtifactSourceEntity source = sourceRepository.save(new AssistantArtifactSourceEntity(
                artifactId,
                artifact.getSessionId(),
                artifact.getOwnerUserId(),
                normalizedTitle,
                locator.trim(),
                content,
                AssistantAccessService.sha256Hex(content),
                normalizedCoverage,
                startOffset,
                endOffset,
                now));
        access.recordEvent(
                session,
                artifact.getRunId(),
                "ARTIFACT_SOURCE_ADDED",
                Map.of("artifactId", artifactId, "sourceId", source.getId()));
        return toSourceView(source);
    }

    @Transactional(readOnly = true)
    public SourceCoverageView sourceCoverage(long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        List<AssistantArtifactSourceEntity> sources =
                sourceRepository.findByArtifactIdOrderByIdAsc(artifactId);
        long covered = sources.stream().filter(source -> "COVERED".equals(source.getCoverageStatus())).count();
        long partial = sources.stream().filter(source -> "PARTIAL".equals(source.getCoverageStatus())).count();
        long uncovered = sources.size() - covered - partial;
        BigDecimal ratio = sources.isEmpty()
                ? BigDecimal.ZERO.setScale(4)
                : BigDecimal.valueOf(covered)
                        .divide(BigDecimal.valueOf(sources.size()), 4, RoundingMode.HALF_UP);
        return new SourceCoverageView(
                artifactId, sources.size(), covered, partial, uncovered, ratio);
    }

    @Transactional(readOnly = true)
    public PageResult<SourceView> listSources(long artifactId, int page, int size, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        AssistantAccessService.validatePage(page, size);
        Page<AssistantArtifactSourceEntity> sources =
                sourceRepository.findByArtifactIdOrderByIdAsc(artifactId, PageRequest.of(page, size));
        return new PageResult<>(
                sources.getContent().stream().map(AssistantArtifactService::toSourceView).toList(),
                page,
                size,
                sources.getTotalElements());
    }

    @Transactional(readOnly = true)
    public SourceManifestView sourceManifest(long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        List<AssistantArtifactSourceEntity> sources =
                sourceRepository.findByArtifactIdOrderByIdAsc(artifactId);
        List<SourceManifestEntry> entries = sources.stream()
                .map(source -> new SourceManifestEntry(
                        source.getId(),
                        source.getTitle(),
                        source.getLocator(),
                        source.getContentHash(),
                        source.getCoverageStatus(),
                        source.getStartOffset(),
                        source.getEndOffset()))
                .toList();
        return new SourceManifestView(
                artifact.getId(), artifact.getContentHash(), clock.instant(), entries);
    }

    @Transactional(readOnly = true)
    public SourceContentView sourceContent(long artifactId, long sourceId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        AssistantArtifactSourceEntity source = sourceRepository.findByIdAndArtifactId(sourceId, artifactId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_ARTIFACT_SOURCE_NOT_FOUND", "Assistant artifact source was not found."));
        return new SourceContentView(
                source.getId(),
                source.getArtifactId(),
                source.getTitle(),
                source.getLocator(),
                source.getContent(),
                source.getContentHash());
    }

    @Transactional(readOnly = true)
    public AdoptionCapabilitiesView adoptionCapabilities(long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        return new AdoptionCapabilitiesView(
                artifactId,
                true,
                artifact.getContentHash(),
                SUPPORTED_TARGET_KINDS,
                adoptionRepository.countByArtifactId(artifactId),
                StringUtils.hasText(artifact.getSeriesKey()));
    }

    @Transactional
    public AdoptionView adopt(
            long artifactId,
            String targetKind,
            String targetObjectId,
            String clientRequestId,
            LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        AssistantSessionEntity session = access.requireSession(artifact.getSessionId(), actor);
        String normalizedTargetKind = requireTrimmed(targetKind, "targetKind", 40);
        String normalizedTargetObjectId = requireTrimmed(targetObjectId, "targetObjectId", 128);
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        AssistantArtifactAdoptionEntity existing = adoptionRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElse(null);
        if (existing != null) {
            if (existing.getArtifactId() != artifactId
                    || !"ARTIFACT".equals(existing.getScope())
                    || !existing.getTargetKind().equals(normalizedTargetKind)
                    || !existing.getTargetObjectId().equals(normalizedTargetObjectId)) {
                throw new ConflictException(
                        "ASSISTANT_ADOPTION_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different adoption request.");
            }
            return toAdoptionView(existing);
        }
        Instant now = clock.instant();
        AssistantArtifactAdoptionEntity adoption = adoptionRepository.save(
                new AssistantArtifactAdoptionEntity(
                        artifactId,
                        session.getId(),
                        session.getOwnerUserId(),
                        "ARTIFACT",
                        normalizedTargetKind,
                        normalizedTargetObjectId,
                        normalizedClientRequestId,
                        now));
        access.recordEvent(
                session,
                artifact.getRunId(),
                "ARTIFACT_ADOPTED",
                Map.of(
                        "artifactId", artifactId,
                        "adoptionId", adoption.getId(),
                        "targetKind", normalizedTargetKind));
        return toAdoptionView(adoption);
    }

    @Transactional(readOnly = true)
    public SeriesAdoptionCapabilitiesView seriesAdoptionCapabilities(
            long artifactId, LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        access.requireSession(artifact.getSessionId(), actor);
        String seriesKey = artifact.getSeriesKey();
        if (!StringUtils.hasText(seriesKey)) {
            return new SeriesAdoptionCapabilitiesView(artifactId, false, null, 0L, List.of());
        }
        List<AssistantArtifactEntity> series =
                artifactRepository.findBySeriesKeyOrderByEpisodeIndexAscIdAsc(seriesKey);
        return new SeriesAdoptionCapabilitiesView(
                artifactId,
                true,
                seriesKey,
                series.size(),
                series.stream().map(AssistantArtifactEntity::getId).toList());
    }

    @Transactional
    public SeriesAdoptionCommitView adoptSeries(
            long artifactId,
            String targetKind,
            String targetObjectId,
            String clientRequestId,
            LocalPrincipal actor) {
        AssistantArtifactEntity artifact = requireArtifact(artifactId);
        AssistantSessionEntity session = access.requireSession(artifact.getSessionId(), actor);
        String seriesKey = artifact.getSeriesKey();
        if (!StringUtils.hasText(seriesKey)) {
            throw new ConflictException(
                    "ASSISTANT_ARTIFACT_NOT_IN_SERIES", "This artifact does not belong to a series.");
        }
        String normalizedTargetKind = requireTrimmed(targetKind, "targetKind", 40);
        String normalizedTargetObjectId = requireTrimmed(targetObjectId, "targetObjectId", 128);
        String normalizedClientRequestId = AssistantAccessService.validateClientRequestId(clientRequestId);
        AssistantArtifactAdoptionEntity existing = adoptionRepository
                .findByOwnerUserIdAndClientRequestId(session.getOwnerUserId(), normalizedClientRequestId)
                .orElse(null);
        AssistantArtifactAdoptionEntity adoption;
        if (existing != null) {
            if (existing.getArtifactId() != artifactId
                    || !"SERIES".equals(existing.getScope())
                    || !existing.getTargetKind().equals(normalizedTargetKind)
                    || !existing.getTargetObjectId().equals(normalizedTargetObjectId)) {
                throw new ConflictException(
                        "ASSISTANT_ADOPTION_IDEMPOTENCY_CONFLICT",
                        "The clientRequestId was already used with a different adoption request.");
            }
            adoption = existing;
        } else {
            adoption = adoptionRepository.save(new AssistantArtifactAdoptionEntity(
                    artifactId,
                    session.getId(),
                    session.getOwnerUserId(),
                    "SERIES",
                    normalizedTargetKind,
                    normalizedTargetObjectId,
                    normalizedClientRequestId,
                    clock.instant()));
            access.recordEvent(
                    session,
                    artifact.getRunId(),
                    "ARTIFACT_SERIES_ADOPTED",
                    Map.of(
                            "artifactId", artifactId,
                            "adoptionId", adoption.getId(),
                            "seriesKey", seriesKey));
        }
        List<AssistantArtifactEntity> series =
                artifactRepository.findBySeriesKeyOrderByEpisodeIndexAscIdAsc(seriesKey);
        return new SeriesAdoptionCommitView(
                artifactId,
                seriesKey,
                series.size(),
                series.stream().map(AssistantArtifactEntity::getId).toList(),
                toAdoptionView(adoption));
    }

    private AssistantArtifactEntity requireArtifact(long artifactId) {
        return artifactRepository.findById(artifactId)
                .orElseThrow(() -> new NotFoundException(
                        "ASSISTANT_ARTIFACT_NOT_FOUND", "Assistant artifact was not found."));
    }

    private static String requireReviewStatus(String status) {
        if (!StringUtils.hasText(status)) {
            throw new ValidationException("INVALID_REVIEW_STATUS", "Review status is required.");
        }
        String normalized = status.trim().toUpperCase(Locale.ROOT);
        if (!REVIEW_STATUSES.contains(normalized)) {
            throw new ValidationException(
                    "INVALID_REVIEW_STATUS",
                    "Review status must be PENDING, APPROVED, REJECTED or CHANGES_REQUESTED.");
        }
        return normalized;
    }

    private static String requireTrimmed(String value, String field, int maxLength) {
        if (!StringUtils.hasText(value) || value.trim().length() > maxLength) {
            throw new ValidationException(
                    "INVALID_" + field.toUpperCase(Locale.ROOT),
                    field + " must be between 1 and " + maxLength + " characters.");
        }
        return value.trim();
    }

    private ArtifactView toArtifactView(AssistantArtifactEntity artifact) {
        return new ArtifactView(
                artifact.getId(),
                artifact.getSessionId(),
                artifact.getOwnerUserId(),
                artifact.getRunId(),
                artifact.getTitle(),
                artifact.getKind(),
                artifact.getMimeType(),
                artifact.getReviewStatus(),
                artifact.getContentHash(),
                artifact.getSeriesKey(),
                artifact.getEpisodeIndex(),
                artifact.getCreatedAt(),
                artifact.getUpdatedAt());
    }

    private static ReviewView toReviewView(AssistantArtifactReviewEntity review) {
        return new ReviewView(
                review.getId(),
                review.getArtifactId(),
                review.getStatus(),
                review.getRating(),
                review.getComment(),
                review.getOwnerUserId(),
                review.getCreatedAt(),
                review.getUpdatedAt());
    }

    private static SourceView toSourceView(AssistantArtifactSourceEntity source) {
        return new SourceView(
                source.getId(),
                source.getArtifactId(),
                source.getTitle(),
                source.getLocator(),
                source.getContentHash(),
                source.getCoverageStatus(),
                source.getStartOffset(),
                source.getEndOffset(),
                source.getCreatedAt());
    }

    private static AdoptionView toAdoptionView(AssistantArtifactAdoptionEntity adoption) {
        return new AdoptionView(
                adoption.getId(),
                adoption.getArtifactId(),
                adoption.getSessionId(),
                adoption.getOwnerUserId(),
                adoption.getScope(),
                adoption.getTargetKind(),
                adoption.getTargetObjectId(),
                adoption.getClientRequestId(),
                adoption.getCreatedAt());
    }

    public record ArtifactView(
            long id,
            long sessionId,
            long ownerUserId,
            Long runId,
            String title,
            String kind,
            String mimeType,
            String reviewStatus,
            String contentHash,
            String seriesKey,
            Integer episodeIndex,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record ArtifactMediaView(long artifactId, String mimeType, JsonNode media) {
    }

    public record ArtifactContentView(
            long artifactId,
            String mimeType,
            String content,
            String contentHash,
            int contentLength) {
    }

    public record ReviewView(
            long id,
            long artifactId,
            String status,
            Integer rating,
            String comment,
            long ownerUserId,
            Instant createdAt,
            Instant updatedAt) {
    }

    public record SourceView(
            long id,
            long artifactId,
            String title,
            String locator,
            String contentHash,
            String coverageStatus,
            Integer startOffset,
            Integer endOffset,
            Instant createdAt) {
    }

    public record SourceCoverageView(
            long artifactId,
            long totalSources,
            long coveredSources,
            long partialSources,
            long uncoveredSources,
            BigDecimal coverageRatio) {
    }

    public record SourceManifestEntry(
            long id,
            String title,
            String locator,
            String contentHash,
            String coverageStatus,
            Integer startOffset,
            Integer endOffset) {
    }

    public record SourceManifestView(
            long artifactId,
            String contentHash,
            Instant generatedAt,
            List<SourceManifestEntry> sources) {
    }

    public record SourceContentView(
            long id,
            long artifactId,
            String title,
            String locator,
            String content,
            String contentHash) {
    }

    public record AdoptionCapabilitiesView(
            long artifactId,
            boolean adoptable,
            String contentHash,
            List<String> supportedTargetKinds,
            long existingAdoptionCount,
            boolean seriesEligible) {
    }

    public record AdoptionView(
            long id,
            long artifactId,
            long sessionId,
            long ownerUserId,
            String scope,
            String targetKind,
            String targetObjectId,
            String clientRequestId,
            Instant createdAt) {
    }

    public record SeriesAdoptionCapabilitiesView(
            long artifactId,
            boolean eligible,
            String seriesKey,
            long artifactCount,
            List<Long> artifactIds) {
    }

    public record SeriesAdoptionCommitView(
            long artifactId,
            String seriesKey,
            long artifactCount,
            List<Long> artifactIds,
            AdoptionView adoption) {
    }
}
