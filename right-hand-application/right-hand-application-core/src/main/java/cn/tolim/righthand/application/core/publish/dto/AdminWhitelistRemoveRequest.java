package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class AdminWhitelistRemoveRequest {

    @NotNull(message = "记录ID不能为空")
    private Long id;
}
