package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminPublishPermissionRequest {

    @NotNull(message = "用户ID不能为空")
    private Long userId;

    @NotNull(message = "发布权限不能为空")
    private Integer publishEnabled;
}
