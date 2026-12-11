package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;

public enum OpsErrorCode implements ErrorCode {

    WALLET_NOT_FOUND(6000, HttpStatus.NOT_FOUND, "ops.wallet_not_found", false),
    RESERVATION_EXISTS(6001, HttpStatus.CONFLICT, "ops.reservation_exists", false),
    RESERVATION_MISSING(6002, HttpStatus.CONFLICT, "ops.reservation_missing", false),
    INVALID_AMOUNT(6003, HttpStatus.BAD_REQUEST, "ops.invalid_amount", false),
    INSUFFICIENT_FUNDS(6004, HttpStatus.CONFLICT, "ops.insufficient_funds", false),
    QUOTA_EXCEEDED(6005, HttpStatus.CONFLICT, "ops.quota_exceeded", false);

    private final int number;
    private final HttpStatus httpStatus;
    private final String messageKey;
    private final boolean deprecated;

    OpsErrorCode(int number, HttpStatus httpStatus, String messageKey, boolean deprecated) {
        this.number = number;
        this.httpStatus = httpStatus;
        this.messageKey = messageKey;
        this.deprecated = deprecated;
    }

    @Override
    public ErrorCodeDomain domain() {
        return ErrorCodeDomain.OPS;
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
