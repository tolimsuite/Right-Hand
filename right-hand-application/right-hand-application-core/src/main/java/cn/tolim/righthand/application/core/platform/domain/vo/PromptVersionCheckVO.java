package cn.tolim.righthand.application.core.platform.domain.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PromptVersionCheckVO {

    private String remark;

    private Integer latestVersion;

    private Integer currentVersion;

    private String status;
}
