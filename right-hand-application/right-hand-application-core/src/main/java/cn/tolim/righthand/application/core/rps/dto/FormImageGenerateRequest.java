package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class FormImageGenerateRequest {
    @NotEmpty(message = "形态ID不能为空")
    private List<Long> formIds;

    @jakarta.validation.constraints.NotBlank(message = "智能体编码不能为空")
    private String agentCode;

    private String modelCode;

    private String resolution;

    private String aspectRatio;
}
