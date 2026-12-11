package cn.tolim.righthand.canvas;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;

public enum CanvasErrorCode implements ErrorCode {

    VERSION_CONFLICT(2000, HttpStatus.CONFLICT, "canvas.version_conflict", false),
    PRECONDITION_FAILED(2001, HttpStatus.CONFLICT, "canvas.precondition_failed", false),
    UNKNOWN_OPERATION_TYPE(2002, HttpStatus.UNPROCESSABLE_ENTITY, "canvas.unknown_operation_type", false),
    INVALID_OPERATION_BATCH(2003, HttpStatus.BAD_REQUEST, "canvas.invalid_operation_batch", false),
    CANVAS_NOT_FOUND(2004, HttpStatus.NOT_FOUND, "canvas.canvas_not_found", false),
    SNAPSHOT_NOT_FOUND(2005, HttpStatus.NOT_FOUND, "canvas.snapshot_not_found", false);

    private final int number;
    private final HttpStatus httpStatus;
    private final String messageKey;
    private final boolean deprecated;

    CanvasErrorCode(int number, HttpStatus httpStatus, String messageKey, boolean deprecated) {
        this.number = number;
        this.httpStatus = httpStatus;
        this.messageKey = messageKey;
        this.deprecated = deprecated;
    }

    @Override
    public ErrorCodeDomain domain() {
        return ErrorCodeDomain.CANVAS;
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
