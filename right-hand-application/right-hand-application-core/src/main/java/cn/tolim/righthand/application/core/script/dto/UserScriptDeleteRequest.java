package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserScriptDeleteRequest {

    @NotNull(message = "剧本ID不能为空")
    private Long id;
}
