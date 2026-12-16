package com.righthand.audit.service;

import com.righthand.audit.domain.AuditAction;
import com.righthand.audit.domain.AuditOutcome;
import com.righthand.support.error.ValidationException;
import java.time.Instant;
import java.util.Locale;
import org.springframework.util.StringUtils;

public record AuditLogFilter(
        Long actorUserId,
        String action,
        AuditOutcome outcome,
        String httpMethod,
        Integer statusCode,
        String traceId,
        String pathContains,
        Instant from,
        Instant to) {
    public AuditLogFilter {
        if (actorUserId != null && actorUserId <= 0) {
            throw new ValidationException("INVALID_ACTOR_USER_ID", "actorUserId must be positive.");
        }
        action = normalizeAction(action);
        httpMethod = normalizeHttpMethod(httpMethod);
        traceId = normalizeOptional(traceId, 64, "INVALID_TRACE_ID", "traceId");
        pathContains = normalizeOptional(pathContains, 512, "INVALID_PATH_FILTER", "path");
        if (statusCode != null && (statusCode < 100 || statusCode > 599)) {
            throw new ValidationException(
                    "INVALID_STATUS_CODE", "statusCode must be between 100 and 599.");
        }
        if (from != null && to != null && from.isAfter(to)) {
            throw new ValidationException("INVALID_TIME_RANGE", "from must not be after to.");
        }
    }

    private static String normalizeAction(String action) {
        if (!StringUtils.hasText(action)) {
            return null;
        }
        return AuditAction.parse(action).name();
    }

    private static String normalizeHttpMethod(String httpMethod) {
        if (!StringUtils.hasText(httpMethod)) {
            return null;
        }
        String normalized = httpMethod.trim().toUpperCase(Locale.ROOT);
        if (normalized.length() > 16) {
            throw new ValidationException(
                    "INVALID_HTTP_METHOD", "httpMethod must not exceed 16 characters.");
        }
        return normalized;
    }

    private static String normalizeOptional(
            String value, int maxLength, String code, String field) {
        if (!StringUtils.hasText(value)) {
            return null;
        }
        String normalized = value.trim();
        if (normalized.length() > maxLength) {
            throw new ValidationException(
                    code, field + " must not exceed " + maxLength + " characters.");
        }
        return normalized;
    }
}