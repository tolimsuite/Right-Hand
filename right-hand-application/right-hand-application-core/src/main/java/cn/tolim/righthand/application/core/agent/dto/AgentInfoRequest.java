package cn.tolim.righthand.application.core.agent.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AgentInfoRequest {
    @NotBlank(message = "智能体编码不能为空")
    private String agentCode;
}
