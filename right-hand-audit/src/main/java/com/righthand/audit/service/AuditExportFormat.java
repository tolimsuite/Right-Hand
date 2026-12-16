package com.righthand.audit.service;

import com.righthand.support.error.ValidationException;
import java.util.Locale;

public enum AuditExportFormat {
    CSV,
    NDJSON;

    public static AuditExportFormat parse(String value) {
        return switch (value.toLowerCase(Locale.ROOT)) {
            case "csv" -> CSV;
            case "ndjson" -> NDJSON;
            default -> throw new ValidationException("INVALID_EXPORT_FORMAT", "format must be csv or ndjson.");
        };
    }
}
