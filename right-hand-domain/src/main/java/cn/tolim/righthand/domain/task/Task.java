package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record Task(Id taskId, Id canvasId, long canvasVersion, String prompt,
                   Map<String, Object> options, TaskStatus status, TaskFailure failure, Instant createdAt) {

    public Task {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(canvasId, "canvasId");
        Validate.range(canvasVersion, "canvasVersion", 0, Long.MAX_VALUE);
        Validate.notBlank(prompt, "prompt");
        options = options == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(options));
        Validate.notNull(status, "status");
        Validate.isTrue((status == TaskStatus.FAILED) == (failure != null),
                CommunalErrorCode.INVALID_ARGUMENT, "failure");
        Validate.notNull(createdAt, "createdAt");
    }

    public Task withStatus(TaskStatus next) {
        Validate.notNull(next, "next");
        if (next == TaskStatus.FAILED) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "failure");
        }
        return transition(next, null);
    }

    public Task fail(TaskFailure taskFailure) {
        Validate.notNull(taskFailure, "failure");
        return transition(TaskStatus.FAILED, taskFailure);
    }

    private Task transition(TaskStatus next, TaskFailure nextFailure) {
        if (!canTransition(status, next)) {
            throw new BizException(CommunalErrorCode.CONFLICT, status.code(), next.code());
        }
        return new Task(taskId, canvasId, canvasVersion, prompt, options, next, nextFailure, createdAt);
    }

    private static boolean canTransition(TaskStatus from, TaskStatus to) {
        return switch (from) {
            case PENDING -> to == TaskStatus.RUNNING;
            case RUNNING -> to == TaskStatus.RETRYING || to == TaskStatus.SUCCEEDED || to == TaskStatus.FAILED;
            case RETRYING -> to == TaskStatus.RUNNING;
            case SUCCEEDED, FAILED -> false;
        };
    }
}
