package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DeleteGenRecordRequest {

    @NotNull(message = "分镜不存在")
    private Long storyboardId;

    @NotNull(message = "记录不存在")
    private Long recordId;
}
