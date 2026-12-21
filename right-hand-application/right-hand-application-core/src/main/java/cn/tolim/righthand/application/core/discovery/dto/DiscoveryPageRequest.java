package cn.tolim.righthand.application.core.discovery.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Public discovery content pagination request")
public class DiscoveryPageRequest {
    @Min(value = 1, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.1}")
    private Integer pageNum = 1;

    @Min(value = 1, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.2}")
    @Max(value = 100, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.3}")
    private Integer pageSize = 24;

    @Size(max = 100, message = "{validation.application_core.discovery.dto.admin_discovery_page_request.4}")
    private String name;

    @Pattern(
            regexp = "^(video|image)?$",
            message = "{validation.application_core.discovery.dto.admin_discovery_page_request.5}")
    private String mediaType;
}
