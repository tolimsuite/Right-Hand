package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record ChannelModelRequest(@NotBlank @Size(max = 200) String modelId,
                                  @NotBlank String capability,
                                  @NotBlank @Size(max = 2000) String baseUrl,
                                  @Size(max = 8192) String apiKey) {
}
