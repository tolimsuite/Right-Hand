package cn.tolim.righthand.application.core.notice.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class NoticeDetailRequest {
    @NotNull(message = "{validation.application_core.faq.dto.faq_detail_request.1}")
    private Long id;
}
