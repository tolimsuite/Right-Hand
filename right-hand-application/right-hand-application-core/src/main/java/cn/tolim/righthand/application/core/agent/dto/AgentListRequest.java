package cn.tolim.righthand.application.core.agent.dto;

import java.util.List;
import lombok.Data;

@Data
public class AgentListRequest {
    private List<String> bizCategoryCodes;

    private Long projectId;

    private Long episodeId;
}
