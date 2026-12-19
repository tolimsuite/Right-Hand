package cn.tolim.righthand.application.core.platform.domain.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class RightHandAiProviderStatusRequest {
    @NotNull(message = "主键不能为空")
    private Long id;

    @NotBlank(message = "状态不能为空")
    private String status;
}
