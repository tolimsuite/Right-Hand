package cn.tolim.righthand.agent.dto;

import com.fasterxml.jackson.annotation.JsonIgnoreProperties;

@JsonIgnoreProperties(ignoreUnknown = true)
public record ToolApprovalViewDto(String taskId, String token, String tool, String argumentsDigest,
                                  String status, String createdAt, String decidedAt) {
}
