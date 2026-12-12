package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.identity.UserStatus;
import jakarta.validation.constraints.NotNull;

public record UserStatusUpdateRequest(@NotNull UserStatus status) {
}
