package com.righthand.support.pagination;

import com.righthand.support.error.ValidationException;

public final class PageValidator {
    public static final int MAX_PAGE_SIZE = 100;

    private PageValidator() {
    }

    public static void validate(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
    }
}
