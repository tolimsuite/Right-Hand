package cn.tolim.righthand.application.core.asset.audio.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReferenceAudioUploadRequest {

    @NotNull(message = "项目不能空")
    private Long projectId;

    private Long episodeId;

    @NotBlank(message = "名称不能空")
    @Size(max = 128, message = "名称过长")
    private String audioName;

    @MediaUrl
    @NotBlank(message = "音频不能空")
    @Size(max = 500, message = "音频地址过长")
    private String audioUrl;
}
