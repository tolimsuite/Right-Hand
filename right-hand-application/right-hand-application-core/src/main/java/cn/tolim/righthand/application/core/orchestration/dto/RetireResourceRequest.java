package cn.tolim.righthand.application.core.orchestration.dto;

import jakarta.validation.constraints.AssertTrue;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class RetireResourceRequest {
    @Size(max = 100, message = "{validation.application_core.orchestration.dto.retire_resource_request.1}")
    private String replacementCode;

    @AssertTrue(message = "{validation.application_core.orchestration.dto.retire_resource_request.2}")
    private Boolean confirmed;
}
