package cn.tolim.righthand.task.error;

import cn.tolim.righthand.communal.error.ErrorCode;
import cn.tolim.righthand.communal.error.ErrorCodeDomain;
import cn.tolim.righthand.communal.error.HttpStatus;

public enum TaskErrorCode implements ErrorCode {

    TASK_NOT_FOUND(3000, HttpStatus.NOT_FOUND, "task.not_found", false),
    INVALID_TRANSITION(3001, HttpStatus.CONFLICT, "task.invalid_transition", false),
    ATTEMPTS_EXHAUSTED(3002, HttpStatus.UNPROCESSABLE_ENTITY, "task.attempts_exhausted", false),
    INVALID_ESTIMATE(3003, HttpStatus.BAD_REQUEST, "task.invalid_estimate", false),
    CANCEL_CONFLICT(3004, HttpStatus.CONFLICT, "task.cancel_conflict", false),
    APPROVAL_CONFLICT(3005, HttpStatus.CONFLICT, "task.approval_conflict", false),
    MODEL_ADMISSION_REJECTED(3006, HttpStatus.TOO_MANY_REQUESTS, "task.model_admission_rejected", false),
    MEDIA_MODEL_UNAVAILABLE(3007, HttpStatus.SERVICE_UNAVAILABLE, "task.media_model_unavailable", false),
    CHANNEL_NOT_FOUND(3008, HttpStatus.NOT_FOUND, "task.channel_not_found", false),
    VOICE_PROFILE_UNAVAILABLE(3009, HttpStatus.UNPROCESSABLE_ENTITY, "task.voice_profile_unavailable", false),
    VOICE_PROFILE_UNRESOLVED(3010, HttpStatus.UNPROCESSABLE_ENTITY, "task.voice_profile_unresolved", false);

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
