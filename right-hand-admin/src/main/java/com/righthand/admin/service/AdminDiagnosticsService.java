package com.righthand.admin.service;

import com.righthand.admin.infrastructure.persistence.AdminDiagnosticEventEntity;
import com.righthand.admin.infrastructure.persistence.AdminDiagnosticEventRepository;
import com.righthand.communal.page.PageResult;
import com.righthand.support.error.NotFoundException;
import com.righthand.support.error.ValidationException;
import java.time.Clock;
import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import java.util.Set;
import org.springframework.data.domain.Page;
import org.springframework.data.domain.Pageable;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class AdminDiagnosticsService {
    private static final Set<String> SEVERITIES = Set.of("INFO", "WARN", "ERROR");
    private static final int MAX_DETAILS_LENGTH = 100000;

    private final AdminDiagnosticEventRepository repository;
    private final Clock clock;

    public AdminDiagnosticsService(AdminDiagnosticEventRepository repository, Clock clock) {
        this.repository = repository;
        this.clock = clock;
    }

    @Transactional
    public DiagnosticView report(Long userId, String severity, String category, String message, String detailsJson) {
        String normalizedSeverity = normalizeSeverity(severity);
        if (!StringUtils.hasText(category) || category.trim().length() > 64) {
            throw new ValidationException("INVALID_DIAGNOSTIC_CATEGORY", "Diagnostic category must be 1 to 64 characters.");
        }
        if (!StringUtils.hasText(message) || message.trim().length() > 1000) {
            throw new ValidationException("INVALID_DIAGNOSTIC_MESSAGE", "Diagnostic message must be 1 to 1000 characters.");
        }
        if (detailsJson != null && detailsJson.length() > MAX_DETAILS_LENGTH) {
            throw new ValidationException("INVALID_DIAGNOSTIC_DETAILS", "Diagnostic details must be at most 100000 characters.");
        }
        AdminDiagnosticEventEntity entity = repository.save(new AdminDiagnosticEventEntity(
                userId, normalizedSeverity, category.trim(), message.trim(), detailsJson, clock.instant()));
        return toView(entity);
    }

    @Transactional(readOnly = true)
    public PageResult<DiagnosticView> list(String severity, int page, int size) {
        Pageable pageable = AdminPaging.validate(page, size);
        Page<AdminDiagnosticEventEntity> result = StringUtils.hasText(severity)
                ? repository.findBySeverityOrderByCreatedAtDescIdDesc(normalizeSeverity(severity), pageable)
                : repository.findAllByOrderByCreatedAtDescIdDesc(pageable);
        return new PageResult<>(result.getContent().stream().map(AdminDiagnosticsService::toView).toList(),
                page, size, result.getTotalElements());
    }

    @Transactional(readOnly = true)
    public Map<String, Long> summary() {
        Map<String, Long> counts = new LinkedHashMap<>();
        for (String severity : List.of("INFO", "WARN", "ERROR")) {
            counts.put(severity, repository.countBySeverity(severity));
        }
        return counts;
    }

    @Transactional
    public void delete(long eventId) {
        if (!repository.existsById(eventId)) {
            throw new NotFoundException("ADMIN_DIAGNOSTIC_NOT_FOUND", "Diagnostic event was not found.");
        }
        repository.deleteById(eventId);
    }

    private static String normalizeSeverity(String severity) {
        if (!StringUtils.hasText(severity)) {
            throw new ValidationException("INVALID_DIAGNOSTIC_SEVERITY", "Diagnostic severity is required.");
        }
        String normalized = severity.trim().toUpperCase(Locale.ROOT);
        if (!SEVERITIES.contains(normalized)) {
            throw new ValidationException("INVALID_DIAGNOSTIC_SEVERITY", "Diagnostic severity must be INFO, WARN or ERROR.");
        }
        return normalized;
    }

    private static DiagnosticView toView(AdminDiagnosticEventEntity entity) {
        return new DiagnosticView(entity.getId(), entity.getUserId(), entity.getSeverity(), entity.getCategory(),
                entity.getMessage(), entity.getDetailsJson(), entity.getCreatedAt());
    }

    public record DiagnosticView(
            Long id, Long userId, String severity, String category, String message,
            String detailsJson, Instant createdAt) {
    }
}
