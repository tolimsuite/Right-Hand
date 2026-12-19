package cn.tolim.righthand.application.core.audit.dto;

import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class AdminAuditActionRequest {

    @NotNull(message = "对象ID不能为空")
    private Long id;

    @NotNull(message = "审核结果不能为空")
    private Boolean pass;

    @Size(max = 500, message = "原因不能超过500字")
    private String reason;
}
