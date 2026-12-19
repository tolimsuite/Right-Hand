package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminWhitelistAddRequest {

    @NotNull(message = "用户ID不能为空")
    private Long userId;

    private String remark;
}
