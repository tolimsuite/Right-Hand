package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class DeleteGenRecordRequest {

    @NotNull(message = "{validation.application_core.storyboard.dto.delete_gen_record_request.1}")
    private Long storyboardId;

    @NotNull(message = "{validation.application_core.storyboard.dto.delete_gen_record_request.2}")
    private Long recordId;
}
