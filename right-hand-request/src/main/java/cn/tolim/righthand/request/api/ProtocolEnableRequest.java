package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.NotBlank;

public record ProtocolEnableRequest(@NotBlank String version) {
}
