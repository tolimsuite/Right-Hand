package cn.tolim.righthand.application.core.audit.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminAuditDetailRequest {

    @NotNull(message = "对象ID不能为空")
    private Long id;
}
