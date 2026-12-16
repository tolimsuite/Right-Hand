package com.righthand.audit.service;

import com.righthand.audit.domain.AuditAction;
import com.righthand.audit.domain.AuditOutcome;
import com.righthand.audit.infrastructure.persistence.AuditLogEntity;
import com.righthand.audit.infrastructure.persistence.AuditLogQueryRepository;
import com.righthand.audit.infrastructure.persistence.AuditLogRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.PageRequest;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class AuditLogService {
    private static final int MAX_PAGE_SIZE = 100;
    private static final int MAX_ACTION_LENGTH = 32;

    private final AuditLogRepository auditLogRepository;
    private final AuditLogQueryRepository auditLogQueryRepository;
    private final Clock clock;

    public AuditLogService(
            AuditLogRepository auditLogRepository,
            AuditLogQueryRepository auditLogQueryRepository,
            Clock clock) {
        this.auditLogRepository = auditLogRepository;
        this.auditLogQueryRepository = auditLogQueryRepository;
        this.clock = clock;
    }

    @Transactional
    public void record(RecordAuditCommand command) {
        Instant occurredAt = clock.instant();
        auditLogRepository.save(new AuditLogEntity(
                command.traceId(),
                command.actorUserId(),
                command.httpMethod(),
                command.path(),
                resolveAction(command),
                command.statusCode(),
                AuditOutcome.fromStatusCode(command.statusCode()),
                command.durationMs(),
                occurredAt));
    }

    @Transactional(readOnly = true)
    public PageResult<AuditLogView> list(AuditLogFilter filter, int page, int size) {
        validatePage(page, size);
        Page<AuditLogEntity> result =
                auditLogQueryRepository.search(filter, PageRequest.of(page, size));
        return new PageResult<>(
                result.getContent().stream().map(AuditLogService::toView).toList(),
                page,
                size,
                result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public AuditLogView detail(long auditLogId) {
        return toView(auditLogRepository.findById(auditLogId)
                .orElseThrow(() -> new NotFoundException(
                        "AUDIT_LOG_NOT_FOUND", "Audit log was not found.")));
    }

    private static String resolveAction(RecordAuditCommand command) {
        if (command.action() != null && !command.action().isBlank()) {
            String action = command.action().trim();
            if (action.length() > MAX_ACTION_LENGTH) {
                throw new ValidationException(
                        "INVALID_AUDIT_ACTION",
                        "Audit action must not exceed " + MAX_ACTION_LENGTH + " characters.");
            }
            return action;
        }
        return AuditAction.fromHttpMethod(command.httpMethod()).name();
    }

    private static void validatePage(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }

    private static AuditLogView toView(AuditLogEntity entity) {
        return new AuditLogView(
                entity.getId(),
                entity.getTraceId(),
                entity.getActorUserId(),
                entity.getHttpMethod(),
                entity.getPath(),
                entity.getAction(),
                entity.getStatusCode(),
                entity.getOutcome(),
                entity.getDurationMs(),
                entity.getOccurredAt());
    }
}
