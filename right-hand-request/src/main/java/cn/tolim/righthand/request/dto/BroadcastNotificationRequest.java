package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record BroadcastNotificationRequest(@NotBlank @Size(max = 200) String title,
                                           @NotBlank @Size(max = 4000) String body,
                                           @Size(max = 32) String refType,
                                           @Size(max = 64) String refId) {
}
