package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class ReferenceAudioListRequest {

    private Integer pageNum;

    private Integer pageSize;

    @NotNull(message = "项目不能空")
    private Long projectId;

    private Long episodeId;

    private String audioName;
}
