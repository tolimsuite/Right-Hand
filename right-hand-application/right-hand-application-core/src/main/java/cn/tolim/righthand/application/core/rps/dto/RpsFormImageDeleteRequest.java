package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RpsFormImageDeleteRequest {
    @NotNull(message = "图片ID不能为空")
    private Long imageId;
}
