package cn.tolim.righthand.application.core.faq.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class FaqDetailRequest {
    @NotNull(message = "ID不能为空")
    private Long id;
}
