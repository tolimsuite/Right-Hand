package cn.tolim.righthand.application.core.storyboard.dto;

import java.util.ArrayList;
import java.util.Collections;
import java.util.List;
import lombok.Data;

@Data
public class ChainTriggerResult {
    private Long childTaskId;

    private List<Long> childTaskIds;

    private String childTaskType;

    private boolean chainRequested;

    private boolean chainFailed;

    private String message;

    public ChainTriggerResult() {}

    public ChainTriggerResult(Long childTaskId, String childTaskType) {
        this(childTaskId, childTaskType, childTaskId != null, false, null);
    }

    public ChainTriggerResult(
            Long childTaskId, String childTaskType, boolean chainRequested, boolean chainFailed, String message) {
        this(
                childTaskId,
                childTaskType,
                childTaskId == null ? Collections.emptyList() : Collections.singletonList(childTaskId),
                chainRequested,
                chainFailed,
                message);
    }

    public ChainTriggerResult(
            Long childTaskId,
            String childTaskType,
            List<Long> childTaskIds,
            boolean chainRequested,
            boolean chainFailed,
            String message) {
        List<Long> safeTaskIds = normalizeChildTaskIds(childTaskIds);
        this.childTaskId = childTaskId != null ? childTaskId : firstChildTaskId(safeTaskIds);
        this.childTaskIds = safeTaskIds;
        this.childTaskType = childTaskType;
        this.chainRequested = chainRequested;
        this.chainFailed = chainFailed;
        this.message = message;
    }

    public static ChainTriggerResult empty() {
        return new ChainTriggerResult(null, null, false, false, null);
    }

    public static ChainTriggerResult success(Long childTaskId, String childTaskType) {
        return new ChainTriggerResult(childTaskId, childTaskType, true, false, null);
    }

    public static ChainTriggerResult success(List<Long> childTaskIds, String childTaskType) {
        return new ChainTriggerResult(null, childTaskType, childTaskIds, true, false, null);
    }

    public static ChainTriggerResult failed(String message) {
        return new ChainTriggerResult(null, null, true, true, message);
    }

    public static ChainTriggerResult failed(String childTaskType, String message) {
        return new ChainTriggerResult(null, childTaskType, true, true, message);
    }

    public static ChainTriggerResult failed(String childTaskType, List<Long> childTaskIds, String message) {
        return new ChainTriggerResult(null, childTaskType, childTaskIds, true, true, message);
    }

    private static List<Long> normalizeChildTaskIds(List<Long> taskIds) {
        if (taskIds == null || taskIds.isEmpty()) {
            return new ArrayList<>();
        }
        List<Long> result = new ArrayList<>();
        for (Long taskId : taskIds) {
            if (taskId != null && taskId > 0 && !result.contains(taskId)) {
                result.add(taskId);
            }
        }
        return result;
    }

    private static Long firstChildTaskId(List<Long> taskIds) {
        return taskIds == null || taskIds.isEmpty() ? null : taskIds.get(0);
    }
}
