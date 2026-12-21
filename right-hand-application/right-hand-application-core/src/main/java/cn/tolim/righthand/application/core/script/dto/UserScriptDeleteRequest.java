package cn.tolim.righthand.application.core.script.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class UserScriptDeleteRequest {

    @NotNull(message = "{validation.application_core.script.dto.user_script_delete_request.1}")
    private Long id;
}
