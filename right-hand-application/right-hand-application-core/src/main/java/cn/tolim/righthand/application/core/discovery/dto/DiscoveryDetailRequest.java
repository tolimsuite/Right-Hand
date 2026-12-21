package cn.tolim.righthand.application.core.discovery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Positive;
import lombok.Data;

@Data
@Schema(description = "Discovery content detail request")
public class DiscoveryDetailRequest {
    @NotNull(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.1}")
    @Positive(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.2}")
    private Long id;
}
