package cn.tolim.righthand.application.core.audit.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminAuditActionRequest {

    @NotNull(message = "{validation.application_core.audit.dto.admin_audit_action_request.1}")
    private Long id;

    @NotNull(message = "{validation.application_core.audit.dto.admin_audit_action_request.2}")
    private Boolean pass;

    @Size(max = 500, message = "{validation.application_core.audit.dto.admin_audit_action_request.3}")
    private String reason;
}
