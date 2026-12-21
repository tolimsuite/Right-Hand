package cn.tolim.righthand.application.core.audit.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminAuditDetailRequest {

    @NotNull(message = "{validation.application_core.audit.dto.admin_audit_action_request.1}")
    private Long id;
}
