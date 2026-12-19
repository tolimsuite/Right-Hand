package cn.tolim.righthand.application.core.compose.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class ComposeStatusRequest {

    @NotBlank(message = "批次号不能为空")
    private String composeBatchId;
}
