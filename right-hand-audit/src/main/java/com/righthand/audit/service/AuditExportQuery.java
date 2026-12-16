package com.righthand.audit.service;

import com.righthand.support.error.ValidationException;
import java.util.Objects;

public record AuditExportQuery(AuditExportFormat format, AuditLogFilter filter, int limit) {
    public static final int DEFAULT_LIMIT = 10_000;
    public static final int MAX_LIMIT = 10_000;

    public AuditExportQuery {
        Objects.requireNonNull(format, "format");
        Objects.requireNonNull(filter, "filter");
        if (limit < 1 || limit > MAX_LIMIT) {
            throw new ValidationException("INVALID_LIMIT", "Limit must be between 1 and 10000.");
        }
    }
}
