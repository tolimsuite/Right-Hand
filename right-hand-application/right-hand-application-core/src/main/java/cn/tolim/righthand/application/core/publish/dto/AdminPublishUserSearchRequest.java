package cn.tolim.righthand.application.core.publish.dto;

import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class AdminPublishUserSearchRequest {

    @NotBlank(message = "{validation.application_core.publish.dto.admin_publish_user_search_request.1}")
    private String keyword;
}
