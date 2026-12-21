package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminPublishPermissionRequest {

    @NotNull(message = "{validation.application_core.publish.dto.admin_publish_permission_request.1}")
    private Long userId;

    @NotNull(message = "{validation.application_core.publish.dto.admin_publish_permission_request.2}")
    private Integer publishEnabled;
}
