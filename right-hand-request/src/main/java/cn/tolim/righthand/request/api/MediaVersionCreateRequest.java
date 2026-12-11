package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record MediaVersionCreateRequest(@NotBlank String assetId,
                                        @NotBlank @Size(max = 120) String mediaType,
                                        @Size(min = 1, max = 128) String createdBy) {
}
