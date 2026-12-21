package cn.tolim.righthand.application.core.upgrade.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Pattern;
import jakarta.validation.constraints.Size;
import lombok.Data;

@Data
public class NginxConfigRequest {
    @NotBlank
    @Pattern(regexp = "[a-f0-9]{64}")
    @Schema(description = "Revision fingerprint returned when reading the configuration")
    private String expectedRevision;

    @Size(max = 255)
    @Schema(description = "Nginx-accessible HTTP(S) backend origin address")
    private String backendOrigin;

    @Size(max = 5)
    @Schema(description = "Maximum upload request size, in MB")
    private String maxBodyMb;

    @Size(max = 4)
    @Schema(description = "Upstream read timeout, in seconds")
    private String readTimeoutSeconds;

    @Size(max = 3)
    @Schema(description = "Upstream connection timeout, in seconds")
    private String connectTimeoutSeconds;

    @Size(max = 2048)
    @Schema(description = "Whitelisted advanced directives, semicolon-separated on a single line")
    private String extraDirectives;
}
