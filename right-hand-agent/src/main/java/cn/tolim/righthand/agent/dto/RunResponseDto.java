package cn.tolim.righthand.agent.dto;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

import java.util.List;

@JsonIgnoreProperties(ignoreUnknown = true)
public record RunResponseDto(String taskId, TaskStatus status, List<OperationDto> operations,
                             ErrorDto error, Boolean replayed, TaskCheckpointDto checkpoint) {
}
