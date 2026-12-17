package com.righthand.asset.service.style;

import com.righthand.asset.entity.style.AssetStyleAnalysisEntity;
import com.righthand.asset.repository.style.AssetStyleAnalysisRepository;
import com.righthand.asset.service.AssetPaging;
import com.righthand.communal.page.PageResult;
import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.List;
import java.util.Optional;
import java.util.regex.Pattern;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AssetStyleAnalysisService {
    private static final Pattern REQUEST_ID = Pattern.compile("[A-Za-z0-9_-]{1,64}");
    private static final List<String> ACTIVE_STATUSES = List.of("PENDING", "PROCESSING");

    private final AssetStyleAnalysisRepository analysisRepository;
    private final Clock clock;

    public AssetStyleAnalysisService(AssetStyleAnalysisRepository analysisRepository, Clock clock) {
        this.analysisRepository = analysisRepository;
        this.clock = clock;
    }

    @Transactional
    public StyleAnalysisView submit(LocalPrincipal actor, SubmitStyleAnalysisCommand command) {
        if (command == null) {
            throw new ValidationException("INVALID_STYLE_ANALYSIS", "Style analysis request is required.");
        }
        String imageUrl = validateImageUrl(command.imageUrl());
        String requestId = validateRequestId(command.requestId());
        Optional<AssetStyleAnalysisEntity> existing =
                analysisRepository.findByOwnerUserIdAndRequestId(actor.id(), requestId);
        if (existing.isPresent()) {
            return toView(existing.get());
        }
        if (findActive(actor.id()).isPresent()) {
            throw new ConflictException(
                    "STYLE_ANALYSIS_IN_PROGRESS", "A style analysis is already in progress for this user.");
        }
        Instant now = clock.instant();
        AssetStyleAnalysisEntity saved =
                analysisRepository.save(new AssetStyleAnalysisEntity(actor.id(), requestId, imageUrl, now));
        return toView(saved);
    }

    @Transactional(readOnly = true)
    public Optional<StyleAnalysisView> active(LocalPrincipal actor) {
        return findActive(actor.id()).map(AssetStyleAnalysisService::toView);
    }

    @Transactional(readOnly = true)
    public StyleAnalysisView status(long analysisId, LocalPrincipal actor) {
        AssetStyleAnalysisEntity analysis = require(analysisId);
        if (!actor.isMgt() && analysis.getOwnerUserId() != actor.id()) {
            throw new ForbiddenException(
                    "STYLE_ANALYSIS_ACCESS_DENIED", "You do not have access to this style analysis.");
        }
        return toView(analysis);
    }

    @Transactional(readOnly = true)
    public PageResult<StyleAnalysisView> list(LocalPrincipal actor, int page, int size) {
        AssetPaging.validate(page, size);
        Page<AssetStyleAnalysisEntity> result = analysisRepository
                .findByOwnerUserIdOrderByCreatedAtDescIdDesc(actor.id(), PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(AssetStyleAnalysisService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    private Optional<AssetStyleAnalysisEntity> findActive(long ownerUserId) {
        for (String status : ACTIVE_STATUSES) {
            Optional<AssetStyleAnalysisEntity> found =
                    analysisRepository.findFirstByOwnerUserIdAndStatusOrderByIdDesc(ownerUserId, status);
            if (found.isPresent()) {
                return found;
            }
        }
        return Optional.empty();
    }

    private AssetStyleAnalysisEntity require(long analysisId) {
        return analysisRepository.findById(analysisId)
                .orElseThrow(() -> new NotFoundException(
                        "STYLE_ANALYSIS_NOT_FOUND", "Style analysis was not found."));
    }

    private static String validateImageUrl(String value) {
        if (!StringUtils.hasText(value) || value.length() > 1024) {
            throw new ValidationException(
                    "INVALID_STYLE_IMAGE_URL", "imageUrl is required and must not exceed 1024 characters.");
        }
        return value.trim();
    }

    private static String validateRequestId(String value) {
        if (value == null || !REQUEST_ID.matcher(value).matches()) {
            throw new ValidationException(
                    "INVALID_STYLE_REQUEST_ID", "requestId must match [A-Za-z0-9_-]{1,64}.");
        }
        return value;
    }

    private static StyleAnalysisView toView(AssetStyleAnalysisEntity entity) {
        return new StyleAnalysisView(
                entity.getId(),
                entity.getOwnerUserId(),
                entity.getRequestId(),
                entity.getImageUrl(),
                entity.getStatus(),
                entity.getAssetName(),
                entity.getPersonalityDesc(),
                entity.getPromptText(),
                entity.getRemark(),
                entity.getErrorMessage(),
                entity.getCreatedAt(),
                entity.getUpdatedAt(),
                entity.getFinishedAt());
    }

    public record SubmitStyleAnalysisCommand(String imageUrl, String requestId) {
    }

    public record StyleAnalysisView(
            long id,
            long ownerUserId,
            String requestId,
            String imageUrl,
            String status,
            String assetName,
            String personalityDesc,
            String promptText,
            String remark,
            String errorMessage,
            Instant createdAt,
            Instant updatedAt,
            Instant finishedAt) {
    }
}
