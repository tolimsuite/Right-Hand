package cn.tolim.righthand.application.core.projectgenconfig.vo;

import cn.tolim.righthand.application.core.agent.vo.AgentInfoVO;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class ProjectGenConfigVO {
    private String sceneCode;

    private String agentCode;

    @MediaUrl
    private String agentIconUrl;

    private String modelCode;

    private String resolution;

    private String aspectRatio;

    private String source;

    private String mode;

    private List<AiModelVO> availableModels;

    private List<String> agentPool;

    private List<AgentInfoVO> agentOptions;

    private Boolean applicable;
}
