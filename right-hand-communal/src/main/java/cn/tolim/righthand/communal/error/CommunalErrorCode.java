package cn.tolim.righthand.communal.error;

public enum CommunalErrorCode implements ErrorCode {

    INVALID_ARGUMENT(1000, HttpStatus.BAD_REQUEST, "communal.invalid_argument", false),
    VALIDATION_FAILED(1001, HttpStatus.BAD_REQUEST, "communal.validation_failed", false),
    INVALID_ENUM_CODE(1002, HttpStatus.BAD_REQUEST, "communal.invalid_enum_code", false),
    INVALID_IDEMPOTENCY_KEY(1003, HttpStatus.BAD_REQUEST, "communal.invalid_idempotency_key", false),
    CURRENCY_MISMATCH(1004, HttpStatus.BAD_REQUEST, "communal.currency_mismatch", false),
    SORT_FIELD_NOT_ALLOWED(1005, HttpStatus.BAD_REQUEST, "communal.sort_field_not_allowed", false),
    UNAUTHENTICATED(1006, HttpStatus.UNAUTHORIZED, "communal.unauthenticated", false),
    FORBIDDEN(1007, HttpStatus.FORBIDDEN, "communal.forbidden", false),
    NOT_FOUND(1008, HttpStatus.NOT_FOUND, "communal.not_found", false),
    CONFLICT(1009, HttpStatus.CONFLICT, "communal.conflict", false),
    RATE_LIMITED(1010, HttpStatus.TOO_MANY_REQUESTS, "communal.rate_limited", false),
    INTERNAL_ERROR(1011, HttpStatus.INTERNAL_SERVER_ERROR, "communal.internal_error", false),
    SERVICE_UNAVAILABLE(1012, HttpStatus.SERVICE_UNAVAILABLE, "communal.service_unavailable", false);

    private final int number;
    private final HttpStatus httpStatus;
    private final String messageKey;
    private final boolean deprecated;

    CommunalErrorCode(int number, HttpStatus httpStatus, String messageKey, boolean deprecated) {
        this.number = number;
        this.httpStatus = httpStatus;
        this.messageKey = messageKey;
        this.deprecated = deprecated;
    }

    @Override
    public ErrorCodeDomain domain() {
        return ErrorCodeDomain.COMMUNAL;
    }

    @Override
    public int number() {
        return number;
    }

    @Override
    public String messageKey() {
        return messageKey;
    }

    @Override
    public HttpStatus httpStatus() {
        return httpStatus;
    }

    @Override
    public boolean deprecated() {
        return deprecated;
    }
}
