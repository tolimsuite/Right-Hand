package cn.tolim.righthand.agent.api;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ErrorDto(String code, String message, String traceId) {
}
