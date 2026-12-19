package cn.tolim.righthand.application.core.prompt.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class OfficialPromptItemVO {

    private Long id;

    private String categoryCode;

    private String categoryName;

    private String itemName;

    private String promptText;

    private String promptTextEn;

    @MediaUrl
    private String coverUrl;

    private Long sortOrder;

    private String remark;
}
