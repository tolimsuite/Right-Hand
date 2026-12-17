package com.righthand.asset.service;

import com.righthand.support.error.ValidationException;
import com.righthand.support.pagination.PageValidator;

public final class AssetPaging {

    private AssetPaging() {
    }

    public static void validate(int page, int size) {
        PageValidator.validate(page, size);
    }
}
