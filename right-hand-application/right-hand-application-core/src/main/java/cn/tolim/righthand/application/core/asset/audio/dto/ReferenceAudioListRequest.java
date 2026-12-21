package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReferenceAudioListRequest {

    private Integer pageNum;

    private Integer pageSize;

    @NotNull(message = "{validation.application_core.asset.audio.dto.reference_audio_list_request.1}")
    private Long projectId;

    private Long episodeId;

    private String audioName;
}
