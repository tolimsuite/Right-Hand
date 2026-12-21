package cn.tolim.righthand.application.core.step.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StepAdvanceRequest {

    @NotNull(message = "{validation.application_core.episode.dto.user_episode_create_request.1}")
    private Long projectId;

    private Long episodeId;

    @NotNull(message = "{validation.application_core.step.dto.step_advance_request.1}")
    private Integer completedStep;
}
