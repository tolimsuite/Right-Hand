package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class PromptLibDetailRequest {

    @NotNull(message = "{validation.application_core.prompt.dto.prompt_lib_delete_request.1}")
    private Long id;
}
