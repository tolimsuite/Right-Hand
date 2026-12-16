package com.righthand.audit.domain;

import com.righthand.support.error.ValidationException;
import java.util.Locale;

public enum AuditAction {
    CREATE,
    UPDATE,
    DELETE;

    public static AuditAction fromHttpMethod(String httpMethod) {
        return switch (httpMethod.toUpperCase(Locale.ROOT)) {
            case "POST" -> CREATE;
            case "PUT", "PATCH" -> UPDATE;
            case "DELETE" -> DELETE;
            default -> throw new IllegalArgumentException(
                    "Audited HTTP method is not supported: " + httpMethod);
        };
    }

    public static AuditAction parse(String value) {
        if (value == null) {
            throw invalidAction();
        }
        try {
            return AuditAction.valueOf(value.trim().toUpperCase(Locale.ROOT));
        } catch (IllegalArgumentException exception) {
            throw invalidAction();
        }
    }

    private static ValidationException invalidAction() {
        return new ValidationException(
                "INVALID_ACTION", "action must be one of CREATE, UPDATE, DELETE.");
    }
}
