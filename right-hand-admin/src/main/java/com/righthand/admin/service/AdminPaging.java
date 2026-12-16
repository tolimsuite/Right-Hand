package com.righthand.admin.service;

import com.righthand.support.error.ValidationException;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public final class AdminPaging {
    private static final int MAX_PAGE_SIZE = 100;

    private AdminPaging() {
    }

    public static Pageable validate(int page, int size) {
        if (page < 0) {
            throw new ValidationException("INVALID_PAGE", "Page must not be negative.");
        }
        if (size < 1 || size > MAX_PAGE_SIZE) {
            throw new ValidationException("INVALID_PAGE_SIZE", "Page size must be between 1 and 100.");
        }
        return PageRequest.of(page, size);
    }
}
