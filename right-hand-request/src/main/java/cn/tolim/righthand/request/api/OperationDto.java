package cn.tolim.righthand.request.api;

import java.util.List;
import java.util.Map;

public record OperationDto(String operationId, String taskId, String type, OperationTargetDto target,
                           Map<String, Object> params, Preconditions preconditions,
                           String idempotencyKey, long canvasVersion) {
}
