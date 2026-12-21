package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class PromptFileQueryRequest {

    @NotBlank(message = "{validation.application_core.prompt.dto.prompt_file_query_request.1}")
    private String promptType;

    @NotBlank(message = "{validation.application_core.prompt.dto.prompt_file_query_request.2}")
    private String remark;

    private String lang;
}
