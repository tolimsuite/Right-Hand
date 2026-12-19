package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class FormCardImageGenerateRequest {
    @NotEmpty(message = "图片ID不能为空")
    private List<Long> imageIds;

    @jakarta.validation.constraints.NotBlank(message = "智能体编码不能为空")
    private String agentCode;

    private String modelCode;

    private String resolution;

    private String aspectRatio;
}
