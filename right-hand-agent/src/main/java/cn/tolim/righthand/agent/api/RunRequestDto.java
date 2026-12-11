package cn.tolim.righthand.agent.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;
import com.fasterxml.jackson.annotation.JsonInclude;

import java.util.Map;

@JsonIgnoreProperties(ignoreUnknown = true)
@JsonInclude(JsonInclude.Include.NON_NULL)
public record RunRequestDto(String taskId, String canvasId, Long canvasVersion, String prompt,
                            Map<String, Object> options, TaskCheckpointDto checkpoint) {
}
