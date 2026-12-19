package cn.tolim.righthand.application.core.prompt.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class OfficialPromptCategoryVO {

    private String categoryCode;

    private String categoryName;

    private Integer itemCount;

    private Integer sortOrder;
}
