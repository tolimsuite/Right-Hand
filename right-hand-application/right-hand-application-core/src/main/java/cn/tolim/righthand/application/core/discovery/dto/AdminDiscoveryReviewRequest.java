package cn.tolim.righthand.application.core.discovery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Admin discovery content moderation operation request")
public class AdminDiscoveryReviewRequest {
    @NotNull(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.1}")
    @Positive(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.2}")
    private Long id;

    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_review_request.3}")
    @Pattern(
            regexp = "^(APPROVE|REJECT|REVOKE)$",
            message = "{validation.application_core.discovery.dto.admin_discovery_review_request.4}")
    private String action;

    @Size(max = 500, message = "{validation.application_core.discovery.dto.admin_discovery_review_request.5}")
    private String reason;
}
