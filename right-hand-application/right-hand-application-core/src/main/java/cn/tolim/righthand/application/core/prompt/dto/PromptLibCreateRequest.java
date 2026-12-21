package cn.tolim.righthand.application.core.prompt.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PromptLibCreateRequest {

    @NotBlank(message = "{validation.application_core.prompt.dto.prompt_file_query_request.1}")
    private String promptType;

    @NotBlank(message = "{validation.application_core.prompt.dto.prompt_lib_create_request.1}")
    @Size(max = 100, message = "{validation.application_core.prompt.dto.prompt_lib_create_request.2}")
    private String promptName;

    private String promptContent;

    @NotBlank(message = "{validation.application_core.prompt.dto.prompt_lib_create_request.3}")
    @MediaUrl
    private String coverUrl;

    private String remark;
}
