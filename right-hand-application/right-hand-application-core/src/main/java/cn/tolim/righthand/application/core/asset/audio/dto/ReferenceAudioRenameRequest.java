package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class ReferenceAudioRenameRequest {

    @NotNull(message = "主键不能空")
    private Long id;

    @NotBlank(message = "名称不能空")
    @Size(max = 128, message = "名称过长")
    private String audioName;
}
