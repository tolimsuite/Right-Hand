package cn.tolim.righthand.request.dto;

import jakarta.validation.Valid;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotEmpty;
import jakarta.validation.constraints.Size;

import java.util.List;

public record ChannelSaveRequest(@NotBlank @Size(max = 200) String name,
                                 Boolean enabled,
                                 @NotEmpty @Size(max = 20) List<@Valid ChannelModelRequest> models) {
}
