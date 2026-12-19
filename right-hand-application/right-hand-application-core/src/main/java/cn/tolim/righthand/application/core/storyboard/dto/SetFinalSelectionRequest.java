package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SetFinalSelectionRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long storyboardId;

    @NotNull(message = "记录ID不能为空")
    private Long recordId;

    @NotBlank(message = "产物类型不能为空")
    private String recordType;
}
