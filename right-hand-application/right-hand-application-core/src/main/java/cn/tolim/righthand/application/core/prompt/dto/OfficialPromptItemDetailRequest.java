package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OfficialPromptItemDetailRequest {

    @NotNull(message = "ID不能为空")
    private Long id;
}
