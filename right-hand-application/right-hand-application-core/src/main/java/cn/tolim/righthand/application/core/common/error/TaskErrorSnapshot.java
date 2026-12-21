package cn.tolim.righthand.application.core.common.error;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.util.UserFacingErrorMessage;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Map;
import java.util.Objects;

public final class TaskErrorSnapshot {
    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final int MAX_MESSAGE_LENGTH = 200;
    private static final int MAX_SNAPSHOT_LENGTH = 4000;

    private TaskErrorSnapshot() {}

    public static String write(TaskErrorResult error) {
        if (Objects.isNull(error)) {
            return null;
        }
        try {
            TaskErrorCode code = TaskErrorCode.valueOf(error.getErrorCode());
            return MAPPER.writeValueAsString(Map.of(
                    "errorCode", code.name(),
                    "userMessage",
                            StrUtil.sub(
                                    StrUtil.blankToDefault(error.getUserMessage(), code.getUserMessage()),
                                    0,
                                    MAX_MESSAGE_LENGTH)));
        } catch (Exception ex) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.common.error.task_error_snapshot.1"), ex);
        }
    }

    public static String fromMessage(String message) {
        return StrUtil.isBlank(message) ? null : write(ErrorNormalizer.classifyByMessage(message));
    }

    public static TaskErrorResult read(String snapshot) {
        if (StrUtil.isBlank(snapshot) || snapshot.length() > MAX_SNAPSHOT_LENGTH) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(snapshot);
            TaskErrorCode code = TaskErrorCode.valueOf(node.path("errorCode").asText());
            TaskErrorResult error = TaskErrorResult.of(code);
            String message = node.path("userMessage").asText(null);
            if (StrUtil.isNotBlank(message) && !ErrorNormalizer.usesProtectedUserMessage(code)) {
                error.setUserMessage(StrUtil.sub(
                        UserFacingErrorMessage.localize(message, code.getUserMessage()), 0, MAX_MESSAGE_LENGTH));
            }
            return error;
        } catch (Exception ex) {
            return null;
        }
    }

    public static TaskErrorResult resolve(String snapshot, String modelCode, String rawMessage) {
        TaskErrorResult error = read(snapshot);
        if (Objects.isNull(error)) {
            return ErrorNormalizer.classify(null, modelCode, -1, rawMessage);
        }
        error.setRawMessage(rawMessage);
        return error;
    }

    public static TaskErrorResult fromTask(RightHandExtractTask task) {
        return resolve(task.getErrorDetailJson(), task.getModelCode(), task.getErrorMessage());
    }

    public static TaskErrorResult fromTask(RightHandMediaTask task) {
        return resolve(task.getErrorDetailJson(), task.getModelName(), task.getErrorMessage());
    }
}
