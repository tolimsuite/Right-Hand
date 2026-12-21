package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminPublishActionRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long id;

    @Size(max = 500, message = "{validation.application_core.audit.dto.admin_audit_action_request.3}")
    private String reason;
}
