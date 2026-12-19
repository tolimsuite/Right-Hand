package cn.tolim.righthand.application.core.agent.dto;

import lombok.Data;

@Data
public class AgentQueryRequest {
    private String bizCategoryCode;

    private String name;

    private String agentCode;

    private Integer status;
}
