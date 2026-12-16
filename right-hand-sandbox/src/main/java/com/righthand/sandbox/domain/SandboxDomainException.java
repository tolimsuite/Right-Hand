package com.righthand.sandbox.domain;

import com.righthand.support.error.DomainException;

public final class SandboxDomainException extends DomainException {
    public SandboxDomainException(String code, String message) {
        super(code, message);
    }

    public SandboxDomainException(String code, String message, Throwable cause) {
        super(code, message, cause);
    }
}
