package com.righthand.audit.domain;

import com.righthand.support.error.ValidationException;
import java.util.Locale;

public enum AuditOutcome {
    SUCCESS,
    FAILURE;

    public static AuditOutcome fromStatusCode(int statusCode) {
        return statusCode >= 200 && statusCode < 400 ? SUCCESS : FAILURE;
    }

    public static AuditOutcome parse(String value) {
        if (value == null) {
            throw invalidOutcome();
        }
        try {
            return AuditOutcome.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw invalidOutcome();
        }
    }

    private static ValidationException invalidOutcome() {
        return new ValidationException(
                "INVALID_OUTCOME", "outcome must be one of SUCCESS, FAILURE.");
    }
}