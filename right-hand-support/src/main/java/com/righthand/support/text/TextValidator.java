package com.righthand.support.text;

import com.righthand.support.error.ValidationException;

public final class TextValidator {
    private TextValidator() {
    }

    public static String trimToNull(String value) {
        return value == null || value.isBlank() ? null : value.trim();
    }

    public static String requireText(String value, String code, String message) {
        if (value == null || value.isBlank()) {
            throw new ValidationException(code, message);
        }
        return value.trim();
    }
}
