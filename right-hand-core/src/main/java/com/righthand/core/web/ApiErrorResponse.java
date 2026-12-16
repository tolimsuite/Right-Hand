package com.righthand.core.web;

import java.util.List;

public record ApiErrorResponse(String code, String message, String traceId, List<FieldViolation> fieldErrors) {
    public ApiErrorResponse {
        fieldErrors = fieldErrors == null ? List.of() : List.copyOf(fieldErrors);
    }

    public static ApiErrorResponse of(String code, String message, String traceId) {
        return new ApiErrorResponse(code, message, traceId, List.of());
    }
}
