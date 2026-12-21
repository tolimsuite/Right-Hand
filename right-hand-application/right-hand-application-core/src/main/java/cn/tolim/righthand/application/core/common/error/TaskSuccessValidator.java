package cn.tolim.righthand.application.core.common.error;

import cn.tolim.righthand.support.i18n.Messages;
import org.apache.commons.lang3.StringUtils;

public final class TaskSuccessValidator {

    private TaskSuccessValidator() {}

    public static TaskErrorResult validateImage(String originUrl, String ossUrl, boolean requireOss) {
        if (StringUtils.isBlank(originUrl) && StringUtils.isBlank(ossUrl)) {
            return TaskErrorResult.of(TaskErrorCode.RESULT_INVALID, "SUCCEEDED but no image URL found");
        }
        if (requireOss && StringUtils.isBlank(ossUrl)) {
            return TaskErrorResult.of(TaskErrorCode.OSS_PERSIST_FAILED, "SUCCEEDED but oss URL not ready");
        }
        return null;
    }

    public static TaskErrorResult validateVideo(String originUrl, String ossUrl, boolean requireOss) {
        if (StringUtils.isBlank(originUrl) && StringUtils.isBlank(ossUrl)) {
            return TaskErrorResult.of(TaskErrorCode.RESULT_INVALID, "SUCCEEDED but no video URL found");
        }
        if (requireOss && StringUtils.isBlank(ossUrl)) {
            return TaskErrorResult.of(TaskErrorCode.OSS_PERSIST_FAILED, "SUCCEEDED but oss URL not ready");
        }
        return null;
    }

    public static TaskErrorResult validateText(String textContent) {
        if (StringUtils.isBlank(textContent)) {
            TaskErrorResult error =
                    TaskErrorResult.of(TaskErrorCode.RESULT_INVALID, "SUCCEEDED but text content is empty");
            error.setUserMessage(Messages.get("error.application_core.common.error.task_success_validator.1"));
            return error;
        }
        return null;
    }
}
