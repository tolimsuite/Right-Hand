package cn.tolim.righthand.application.core.notice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class NoticeDetailRequest {
    @NotNull(message = "ID不能为空")
    private Long id;
}
