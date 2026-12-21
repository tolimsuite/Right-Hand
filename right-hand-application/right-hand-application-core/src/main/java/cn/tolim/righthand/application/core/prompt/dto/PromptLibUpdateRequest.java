package cn.tolim.righthand.application.core.prompt.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class PromptLibUpdateRequest {

    @NotNull(message = "{validation.application_core.prompt.dto.prompt_lib_delete_request.1}")
    private Long id;

    @Size(max = 100, message = "{validation.application_core.prompt.dto.prompt_lib_create_request.2}")
    private String promptName;

    private String promptContent;

    @MediaUrl
    private String coverUrl;

    private String remark;
}
