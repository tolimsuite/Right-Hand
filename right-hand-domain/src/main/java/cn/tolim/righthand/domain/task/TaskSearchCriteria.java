package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.util.Set;

public record TaskSearchCriteria(Id canvasId, Set<TaskStatus> statuses, String providerId, String modelId) {

    public TaskSearchCriteria {
        Validate.notNull(canvasId, "canvasId");
        statuses = statuses == null ? Set.of() : Set.copyOf(statuses);
        providerId = optionalNotBlank(providerId, "providerId");
        modelId = optionalNotBlank(modelId, "modelId");
    }

    private static String optionalNotBlank(String value, String name) {
        return value == null ? null : Validate.notBlank(value, name);
    }
}
