package cn.tolim.righthand.application.core.agent.vo;

import java.util.List;
import lombok.Data;

@Data
public class AgentListGroupVO {
    private String bizCategoryCode;

    private List<AgentInfoVO> agents;
}
