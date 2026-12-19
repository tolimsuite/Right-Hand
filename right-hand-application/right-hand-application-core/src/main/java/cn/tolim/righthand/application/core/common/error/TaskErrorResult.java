package cn.tolim.righthand.application.core.common.error;

import cn.tolim.righthand.support.util.UserFacingErrorMessage;
import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class TaskErrorResult {
    private String taskStatus;
    private String errorCode;

    private String errorType;

    private String errorSource;
    private String userMessage;

    @JsonIgnore
    private String rawMessage;

    private boolean retryable;
    private String billingStatus;

    private String refundStatus;

    public String getErrorMessage() {
        return getUserMessage();
    }

    public String getUserMessage() {
        return UserFacingErrorMessage.localize(userMessage, TaskErrorCode.AI_GENERATION_FAILED.getUserMessage());
    }

    public static TaskErrorResult of(TaskErrorCode code, String rawMessage) {
        return TaskErrorResult.builder()
                .taskStatus("FAILED")
                .errorCode(code.name())
                .errorType(code.getErrorType())
                .errorSource(code.getErrorSource())
                .userMessage(code.getUserMessage())
                .rawMessage(rawMessage)
                .retryable(code.isRetryable())
                .refundStatus(RefundStatusMapper.NONE)
                .build();
    }

    public static TaskErrorResult of(TaskErrorCode code) {
        return of(code, null);
    }

    public static TaskErrorResult unknown(String rawMessage) {
        return of(TaskErrorCode.UNKNOWN, rawMessage);
    }
}
