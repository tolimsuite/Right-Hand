package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GenRecordListRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long storyboardId;

    private String genType;
}
