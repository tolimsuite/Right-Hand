package cn.tolim.righthand.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record KernelRecallResponseDto(String sessionId, String recalled, String persistent, String prompt) {
}
