package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminWhitelistAddRequest {

    @NotNull(message = "{validation.application_core.publish.dto.admin_publish_permission_request.1}")
    private Long userId;

    private String remark;
}
