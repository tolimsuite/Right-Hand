package cn.tolim.righthand.application.core.prompt.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PromptLibUpdateRequest {

    @NotNull(message = "提示词ID不能为空")
    private Long id;

    @Size(max = 100, message = "提示词名称不能超过100个字符")
    private String promptName;

    private String promptContent;

    @MediaUrl
    private String coverUrl;

    private String remark;
}
