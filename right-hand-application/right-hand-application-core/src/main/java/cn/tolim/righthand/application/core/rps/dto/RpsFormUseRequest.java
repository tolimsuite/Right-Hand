package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RpsFormUseRequest {

    @NotNull(message = "形态ID不能为空")
    private Long id;
}
