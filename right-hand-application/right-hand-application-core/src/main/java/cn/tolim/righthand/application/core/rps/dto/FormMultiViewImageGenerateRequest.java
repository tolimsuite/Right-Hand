package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class FormMultiViewImageGenerateRequest {
    @NotNull(message = "形态不存在")
    private Long formId;

    @NotBlank(message = "参考图缺失")
    private String imageUrl;

    @NotBlank(message = "机位缺失")
    private String anglePrompt;

    @NotBlank(message = "模型不能空")
    private String modelCode;

    private String aspectRatio;
}
