package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

public record PluginInstallRequest(@NotBlank String name, @NotBlank String version, @NotBlank String sha256,
                                   @NotBlank String sourceBase64) {
}
