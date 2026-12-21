package cn.tolim.righthand.application.core.compose.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ComposeStatusRequest {

    @NotBlank(message = "{validation.application_core.compose.dto.compose_status_request.1}")
    private String composeBatchId;
}
