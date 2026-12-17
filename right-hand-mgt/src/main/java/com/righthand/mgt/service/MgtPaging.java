package com.righthand.mgt.service;

import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import org.springframework.data.domain.PageRequest;
import org.springframework.data.domain.Pageable;

public final class MgtPaging {

    private MgtPaging() {
    }

    public static Pageable validate(int page, int size) {
        PageValidator.validate(page, size);
        return PageRequest.of(page, size);
    }
}
