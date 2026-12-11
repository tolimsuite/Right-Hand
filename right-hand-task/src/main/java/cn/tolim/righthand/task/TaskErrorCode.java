package cn.tolim.righthand.task;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;

public enum TaskErrorCode implements ErrorCode {

    TASK_NOT_FOUND(3000, HttpStatus.NOT_FOUND, "task.not_found", false),
    INVALID_TRANSITION(3001, HttpStatus.CONFLICT, "task.invalid_transition", false),
    ATTEMPTS_EXHAUSTED(3002, HttpStatus.UNPROCESSABLE_ENTITY, "task.attempts_exhausted", false),
    INVALID_ESTIMATE(3003, HttpStatus.BAD_REQUEST, "task.invalid_estimate", false),
    CANCEL_CONFLICT(3004, HttpStatus.CONFLICT, "task.cancel_conflict", false),
    APPROVAL_CONFLICT(3005, HttpStatus.CONFLICT, "task.approval_conflict", false);

    private final int number;
    private final HttpStatus httpStatus;
    private final String messageKey;
    private final boolean deprecated;

    TaskErrorCode(int number, HttpStatus httpStatus, String messageKey, boolean deprecated) {
        this.number = number;
        this.httpStatus = httpStatus;
        this.messageKey = messageKey;
        this.deprecated = deprecated;
    }

    @Override
    public ErrorCodeDomain domain() {
        return ErrorCodeDomain.TASK;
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
