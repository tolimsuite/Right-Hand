package com.righthand.runtime.service;

import com.righthand.identity.domain.LocalPrincipal;
import com.righthand.runtime.infrastructure.persistence.RuntimeTestGrantEntity;
import com.righthand.runtime.infrastructure.persistence.RuntimeTestGrantRepository;
import com.righthand.support.error.ConflictException;
import com.righthand.support.error.ForbiddenException;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class RuntimeTestGrantService {
    private static final Set<String> MEMBER_TYPES = Set.of("SKILL", "AGENT");
    private static final long GRANT_TTL_SECONDS = 600L;

    private final RuntimeTestGrantRepository grantRepository;
    private final Clock clock;

    public RuntimeTestGrantService(RuntimeTestGrantRepository grantRepository, Clock clock) {
        this.grantRepository = grantRepository;
        this.clock = clock;
    }

    @Transactional
    public RuntimeViews.RuntimeTestGrantView createGrant(
            long adminUserId, String memberType, long memberId, String draftDigest,
            LocalPrincipal actor) {
        if (!MEMBER_TYPES.contains(memberType)) {
            throw new ValidationException(
                    "INVALID_TEST_GRANT_MEMBER_TYPE", "memberType must be SKILL or AGENT.");
        }
        if (adminUserId < 1 || memberId < 1) {
            throw new ValidationException(
                    "INVALID_TEST_GRANT_TARGET", "adminUserId and memberId must be positive.");
        }
        if (!StringUtils.hasText(draftDigest) || draftDigest.length() > 64) {
            throw new ValidationException(
                    "INVALID_TEST_GRANT_DIGEST", "draftDigest must be between 1 and 64 characters.");
        }
        Instant now = clock.instant();
        RuntimeTestGrantEntity saved = grantRepository.save(new RuntimeTestGrantEntity(
                actor.id(), adminUserId, memberType, memberId, draftDigest.trim(),
                now.plusSeconds(GRANT_TTL_SECONDS), now));
        return toView(saved);
    }

    @Transactional(readOnly = true)
    public RuntimeViews.RuntimeTestGrantView getGrant(long grantId, LocalPrincipal actor) {
        RuntimeTestGrantEntity grant = grantRepository.findById(grantId)
                .orElseThrow(() -> new NotFoundException(
                        "TEST_GRANT_NOT_FOUND", "Runtime test grant was not found."));
        if (grant.getUserId() != actor.id() && grant.getAdminUserId() != actor.id() && !actor.isAdmin()) {
            throw new ForbiddenException(
                    "TEST_GRANT_FORBIDDEN", "You do not have access to this runtime test grant.");
        }
        return toView(grant);
    }

    @Transactional
    public RuntimeTestGrantEntity requireUsable(
            long grantId, LocalPrincipal actor, String memberType, long memberId) {
        RuntimeTestGrantEntity grant = grantRepository.findByIdForUpdate(grantId)
                .orElseThrow(() -> new NotFoundException(
                        "TEST_GRANT_NOT_FOUND", "Runtime test grant was not found."));
        if (grant.getAdminUserId() != actor.id()) {
            throw new ForbiddenException(
                    "TEST_GRANT_FORBIDDEN", "This test grant is issued to another administrator.");
        }
        if (!grant.getMemberType().equals(memberType) || grant.getMemberId() != memberId) {
            throw new ConflictException(
                    "TEST_GRANT_MISMATCH", "The runtime member does not match the test grant.");
        }
        if ("CONSUMED".equals(grant.getStatus())) {
            throw new ConflictException(
                    "TEST_GRANT_CONSUMED", "This runtime test grant was already consumed.");
        }
        Instant now = clock.instant();
        if ("EXPIRED".equals(grant.getStatus()) || !grant.getExpiresAt().isAfter(now)) {
            if (!"EXPIRED".equals(grant.getStatus())) {
                grant.expire(now);
                grantRepository.save(grant);
            }
            throw new ConflictException("TEST_GRANT_EXPIRED", "This runtime test grant expired.");
        }
        return grant;
    }

    @Transactional
    public void consume(RuntimeTestGrantEntity grant, String clientRequestId, long runId) {
        grant.consume(clientRequestId, runId, clock.instant());
        grantRepository.save(grant);
    }

    private static RuntimeViews.RuntimeTestGrantView toView(RuntimeTestGrantEntity grant) {
        return new RuntimeViews.RuntimeTestGrantView(
                grant.getId(), grant.getUserId(), grant.getAdminUserId(), grant.getMemberType(),
                grant.getMemberId(), grant.getDraftDigest(), grant.getStatus(),
                grant.getExpiresAt(), grant.getCreatedAt());
    }
}
