package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

public record ProtocolEnableRequest(@NotBlank String version) {
}
