package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class GenRecordDetailRequest {

    @NotNull(message = "{validation.application_core.publish.dto.admin_whitelist_remove_request.1}")
    private Long id;
}
