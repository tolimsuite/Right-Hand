package cn.tolim.righthand.domain.channel;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.regex.Pattern;

public record ChannelTaskState(Status status, ChannelResponse result, String failureCode, String failureMessage) {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    public enum Status {
        PENDING,
        RUNNING,
        SUCCEEDED,
        FAILED,
        CANCELLED
    }

    public ChannelTaskState {
        Validate.notNull(status, "status");
        switch (status) {
            case SUCCEEDED -> {
                Validate.notNull(result, "result");
                Validate.isTrue(failureCode == null && failureMessage == null,
                        CommunalErrorCode.INVALID_ARGUMENT, "failureCode");
            }
            case FAILED -> {
                Validate.isTrue(result == null, CommunalErrorCode.INVALID_ARGUMENT, "result");
                Validate.matches(failureCode, "failureCode", CODE_PATTERN);
                Validate.notBlank(failureMessage, "failureMessage");
            }
            case PENDING, RUNNING, CANCELLED -> {
                Validate.isTrue(result == null, CommunalErrorCode.INVALID_ARGUMENT, "result");
                Validate.isTrue(failureCode == null && failureMessage == null,
                        CommunalErrorCode.INVALID_ARGUMENT, "failureCode");
            }
        }
    }

    public static ChannelTaskState pending() {
        return new ChannelTaskState(Status.PENDING, null, null, null);
    }

    public static ChannelTaskState running() {
        return new ChannelTaskState(Status.RUNNING, null, null, null);
    }

    public static ChannelTaskState succeeded(ChannelResponse result) {
        return new ChannelTaskState(Status.SUCCEEDED, result, null, null);
    }

    public static ChannelTaskState failed(String failureCode, String failureMessage) {
        return new ChannelTaskState(Status.FAILED, null, failureCode, failureMessage);
    }

    public static ChannelTaskState cancelled() {
        return new ChannelTaskState(Status.CANCELLED, null, null, null);
    }

    public boolean isTerminal() {
        return status == Status.SUCCEEDED || status == Status.FAILED || status == Status.CANCELLED;
    }
}
