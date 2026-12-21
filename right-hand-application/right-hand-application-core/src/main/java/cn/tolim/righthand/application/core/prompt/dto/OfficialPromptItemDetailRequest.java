package cn.tolim.righthand.application.core.prompt.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class OfficialPromptItemDetailRequest {

    @NotNull(message = "{validation.application_core.faq.dto.faq_detail_request.1}")
    private Long id;
}
