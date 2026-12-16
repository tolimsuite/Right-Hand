package com.righthand.support.error;

public final class ValidationException extends DomainException {
    public ValidationException(String code, String message) {
        super(code, message);
    }
}
