package com.righthand.model.service;

import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;
import org.springframework.data.domain.PageRequest;

public final class ModelPaging {

    private ModelPaging() {
    }

    public static PageRequest of(int page, int size) {
        PageValidator.validate(page, size);
        return PageRequest.of(page, size);
    }
}
