package cn.tolim.righthand.application.core.project.snapshot.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminProjectCopyLabelRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    @Positive(message = "{validation.application_core.project.snapshot.dto.admin_project_copy_label_request.1}")
    private Long id;

    @Size(max = 32, message = "{validation.application_core.project.snapshot.dto.admin_project_copy_label_request.2}")
    private String copyLabel;
}
