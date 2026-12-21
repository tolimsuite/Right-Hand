package cn.tolim.righthand.application.core.platform.domain.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class SystemPromptUpdateRequest {

    @NotNull(message = "{validation.application_core.faq.dto.faq_detail_request.1}")
    private Long id;

    private String promptName;

    private String promptContent;

    private String promptContentEn;

    private Integer version;

    private Long sortOrder;

    private String status;
}
