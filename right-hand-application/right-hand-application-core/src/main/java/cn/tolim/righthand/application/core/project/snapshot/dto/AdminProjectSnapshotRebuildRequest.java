package cn.tolim.righthand.application.core.project.snapshot.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminProjectSnapshotRebuildRequest {
    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long id;

    @NotBlank(message = "{validation.application_core.project.snapshot.dto.admin_project_snapshot_rebuild_request.1}")
    @Size(
            max = 200,
            message = "{validation.application_core.project.snapshot.dto.admin_project_snapshot_rebuild_request.2}")
    private String reason;
}
