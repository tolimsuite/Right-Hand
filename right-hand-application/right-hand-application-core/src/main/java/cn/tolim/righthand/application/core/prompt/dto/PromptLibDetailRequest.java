package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PromptLibDetailRequest {

    @NotNull(message = "提示词ID不能为空")
    private Long id;
}
