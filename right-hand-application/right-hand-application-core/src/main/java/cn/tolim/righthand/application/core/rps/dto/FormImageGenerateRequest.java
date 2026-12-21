package cn.tolim.righthand.application.core.rps.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class FormImageGenerateRequest {
    @NotEmpty(message = "{validation.application_core.rps.dto.form_image_generate_request.1}")
    private List<Long> formIds;

    @jakarta.validation.constraints.NotBlank(message = "{validation.application_core.agent.dto.agent_info_request.1}")
    private String agentCode;

    private String modelCode;

    private String resolution;

    private String aspectRatio;
}
