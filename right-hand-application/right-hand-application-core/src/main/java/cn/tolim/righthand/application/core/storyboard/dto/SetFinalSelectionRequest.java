package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SetFinalSelectionRequest {

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long storyboardId;

    @NotNull(message = "{validation.application_core.publish.dto.admin_whitelist_remove_request.1}")
    private Long recordId;

    @NotBlank(message = "{validation.application_core.storyboard.dto.set_final_selection_request.1}")
    private String recordType;
}
