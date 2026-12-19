package cn.tolim.righthand.application.core.platform.domain.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PromptVersionItemVO {

    private Integer version;

    private String description;

    private String publishTime;
}
