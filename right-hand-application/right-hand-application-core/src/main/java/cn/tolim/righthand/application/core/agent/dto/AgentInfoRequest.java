package cn.tolim.righthand.application.core.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AgentInfoRequest {
    @NotBlank(message = "{validation.application_core.agent.dto.agent_info_request.1}")
    private String agentCode;
}
