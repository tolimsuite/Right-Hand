package cn.tolim.righthand.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record OperationTargetDto(String canvasId, String elementId) {
}
