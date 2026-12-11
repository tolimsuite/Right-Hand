package cn.tolim.righthand.agent.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OperationPreconditionsDto(String snapshotHash, List<FieldPreconditionDto> fields) {
}
