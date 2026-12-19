package cn.tolim.righthand.application.core.prompt.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PromptLibCreateRequest {

    @NotBlank(message = "提示词分类不能为空")
    private String promptType;

    @NotBlank(message = "提示词名称不能为空")
    @Size(max = 100, message = "提示词名称不能超过100个字符")
    private String promptName;

    private String promptContent;

    @NotBlank(message = "参考图不可为空")
    @MediaUrl
    private String coverUrl;

    private String remark;
}
