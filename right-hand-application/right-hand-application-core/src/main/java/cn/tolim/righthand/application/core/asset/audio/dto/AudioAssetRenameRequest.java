package cn.tolim.righthand.application.core.asset.audio.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AudioAssetRenameRequest {

    @NotNull(message = "主键不能为空")
    private Long id;

    @NotBlank(message = "标题不能为空")
    @Size(max = 200, message = "标题过长")
    private String assetTitle;
}
