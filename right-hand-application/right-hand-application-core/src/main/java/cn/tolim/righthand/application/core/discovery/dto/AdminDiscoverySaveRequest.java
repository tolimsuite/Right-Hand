package cn.tolim.righthand.application.core.discovery.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Positive;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
@Schema(description = "Admin discovery content save request")
public class AdminDiscoverySaveRequest {
    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.1}")
    @Pattern(
            regexp = "^(video|image)$",
            message = "{validation.application_core.discovery.dto.admin_discovery_page_request.5}")
    private String mediaType;

    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.2}")
    @Size(max = 100, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.3}")
    private String name;

    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.4}")
    @Size(max = 1000, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.5}")
    private String description;

    @NotBlank(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.6}")
    @Size(max = 500, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.7}")
    @MediaUrl
    private String coverUrl;

    @Size(max = 500, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.8}")
    @MediaUrl
    private String mediaUrl;

    @Size(max = 500, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.9}")
    @MediaUrl
    private String previewVideoUrl;

    @NotNull(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.10}")
    @Positive(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.11}")
    private Integer mediaWidth;

    @NotNull(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.12}")
    @Positive(message = "{validation.application_core.discovery.dto.admin_discovery_save_request.13}")
    private Integer mediaHeight;

    @Size(max = 4000, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.14}")
    private String promptText;

    @Min(value = 0, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.15}")
    @Max(value = 999999, message = "{validation.application_core.discovery.dto.admin_discovery_save_request.16}")
    private Integer sortOrder = 0;

    @Pattern(regexp = "^[01]$", message = "{validation.application_core.discovery.dto.admin_discovery_save_request.17}")
    private String status = "0";
}
