package cn.tolim.righthand.application.core.project.snapshot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ProjectSnapshotCopyRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    @Positive(message = "{validation.application_core.project.snapshot.dto.admin_project_copy_label_request.1}")
    private Long id;

    @NotBlank(message = "{validation.application_core.project.snapshot.dto.project_snapshot_copy_request.1}")
    @Size(max = 64, message = "{validation.application_core.generation.dto.generation_requests.11}")
    @Pattern(
            regexp = "[A-Za-z0-9._:-]+",
            message = "{validation.application_core.generation.dto.generation_requests.12}")
    private String requestId;

    @Size(max = 100, message = "{validation.application_core.project.snapshot.dto.project_snapshot_copy_request.2}")
    private String projectName;
}
