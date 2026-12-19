package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RpsFormImageUpscaleRequest {
    @NotNull(message = "图片ID不能为空")
    private Long imageId;

    @NotBlank(message = "请选择模型")
    private String modelCode;

    private String resolution;
}
