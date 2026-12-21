package cn.tolim.righthand.application.core.discovery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;
import lombok.EqualsAndHashCode;

@Data
@EqualsAndHashCode(callSuper = true)
@Schema(description = "Consumer discovery video resubmission request")
public class UserDiscoveryResubmitRequest extends UserDiscoverySubmitRequest {
    @NotNull(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.1}")
    @Positive(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.2}")
    private Long id;
}
