package cn.tolim.righthand.agent.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OperationDto(String operationId, String taskId, String type, OperationTargetDto target,
                           Map<String, Object> params, OperationPreconditionsDto preconditions,
                           String idempotencyKey, Long canvasVersion) {
}
