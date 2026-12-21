package cn.tolim.righthand.application.core.discovery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Admin discovery content pagination request")
public class AdminDiscoveryPageRequest {
    @Min(value = 1, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.1}")
    private Integer pageNum = 1;

    @Min(value = 1, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.2}")
    @Max(value = 100, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.3}")
    private Integer pageSize = 20;

    @Size(max = 100, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.4}")
    private String name;

    @Pattern(
            regexp = "^(video|image)?$",
            message = "{validation.application_core.discovery.dto.admin_discovery_page_request.5}")
    private String mediaType;

    @Pattern(
            regexp = "^(USER|ADMIN)?$",
            message = "{validation.application_core.discovery.dto.admin_discovery_page_request.6}")
    private String sourceType;

    @Pattern(
            regexp = "^(PENDING|APPROVED|REJECTED|REVOKED)?$",
            message = "{validation.application_core.discovery.dto.admin_discovery_page_request.7}")
    private String reviewStatus;
}
