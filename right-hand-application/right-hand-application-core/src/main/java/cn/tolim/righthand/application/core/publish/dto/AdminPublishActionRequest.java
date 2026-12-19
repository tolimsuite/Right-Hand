package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminPublishActionRequest {

    @NotNull(message = "项目ID不能为空")
    private Long id;

    @Size(max = 500, message = "原因不能超过500字")
    private String reason;
}
