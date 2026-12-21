package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminWhitelistRemoveRequest {

    @NotNull(message = "{validation.application_core.publish.dto.admin_whitelist_remove_request.1}")
    private Long id;
}
