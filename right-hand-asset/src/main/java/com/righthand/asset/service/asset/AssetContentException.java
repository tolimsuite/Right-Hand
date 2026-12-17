package com.righthand.asset.service.asset;

import com.righthand.support.error.DomainException;

public final class AssetContentException extends DomainException {
    public AssetContentException(String code, String message) {
        super(code, message);
    }

    public AssetContentException(String code, String message, Throwable cause) {
        super(code, message, cause);
    }
}
