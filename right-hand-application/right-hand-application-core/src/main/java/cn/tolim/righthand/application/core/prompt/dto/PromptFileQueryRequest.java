package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PromptFileQueryRequest {

    @NotBlank(message = "提示词分类不能为空")
    private String promptType;

    @NotBlank(message = "备注文件名不能为空")
    private String remark;

    private String lang;
}
