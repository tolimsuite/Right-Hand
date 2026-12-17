package com.righthand.skill.service.style;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.skill.entity.style.StyleAnalysisEntity;
import com.righthand.skill.repository.style.StyleAnalysisRepository;
import com.righthand.skill.service.skill.SkillLifecycleViews;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class StyleAnalysisService {
    private static final String STATUS_SUBMITTED = "SUBMITTED";

    private final StyleAnalysisRepository repository;
    private final Clock clock;

    public StyleAnalysisService(StyleAnalysisRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public SkillLifecycleViews.StyleAnalysisView submit(
            String imageUrl, String requestId, LocalPrincipal actor) {
        if (!StringUtils.hasText(imageUrl) || imageUrl.length() > 8192) {
            throw new ValidationException(
                    "INVALID_STYLE_ANALYSIS_IMAGE", "imageUrl must be between 1 and 8192 characters.");
        }
        if (!StringUtils.hasText(requestId) || requestId.length() > 64
                || !requestId.matches("[A-Za-z0-9_-]{1,64}")) {
            throw new ValidationException(
                    "INVALID_STYLE_ANALYSIS_REQUEST_ID", "requestId must match [A-Za-z0-9_-]{1,64}.");
        }
        StyleAnalysisEntity existing = repository
                .findByOwnerUserIdAndRequestId(actor.id(), requestId).orElse(null);
        if (existing != null) {
            if (!existing.getImageUrl().equals(imageUrl)) {
                throw new ConflictException(
                        "STYLE_ANALYSIS_REQUEST_CONFLICT",
                        "The requestId was already used with a different imageUrl.");
            }
            return toView(existing);
        }
        Instant now = clock.instant();
        StyleAnalysisEntity saved = repository.save(new StyleAnalysisEntity(
                actor.id(), imageUrl, requestId, STATUS_SUBMITTED, now));
        return toView(saved);
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.StyleAnalysisView active(LocalPrincipal actor) {
        return repository.findFirstByOwnerUserIdOrderByUpdatedAtDescIdDesc(actor.id())
                .map(StyleAnalysisService::toView)
                .orElseThrow(() -> new NotFoundException(
                        "STYLE_ANALYSIS_NOT_FOUND", "No style analysis was found."));
    }

    @Transactional(readOnly = true)
    public SkillLifecycleViews.StyleAnalysisView get(long taskId, LocalPrincipal actor) {
        StyleAnalysisEntity entity = repository.findByIdAndOwnerUserId(taskId, actor.id())
                .orElseThrow(() -> new NotFoundException(
                        "STYLE_ANALYSIS_NOT_FOUND", "Style analysis was not found."));
        return toView(entity);
    }

    private static SkillLifecycleViews.StyleAnalysisView toView(StyleAnalysisEntity entity) {
        return new SkillLifecycleViews.StyleAnalysisView(
                entity.getId(), entity.getOwnerUserId(), entity.getImageUrl(), entity.getRequestId(),
                entity.getStatus(), entity.getResultJson(), entity.getErrorMessage(),
                entity.getCreatedAt(), entity.getUpdatedAt());
    }
}
