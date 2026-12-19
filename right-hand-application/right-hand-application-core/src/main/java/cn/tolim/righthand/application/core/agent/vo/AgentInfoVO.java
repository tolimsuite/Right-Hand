package cn.tolim.righthand.application.core.agent.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class AgentInfoVO {
    private Long id;

    private String agentCode;

    private String name;

    @MediaUrl
    private String iconUrl;

    private String subTitle;

    private String introduction;

    private String modelCode;

    private String bizCategoryCode;

    private Integer status;
}
