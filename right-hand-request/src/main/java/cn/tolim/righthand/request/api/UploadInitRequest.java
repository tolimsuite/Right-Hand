package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;

public record UploadInitRequest(@NotBlank String mediaType, @Min(1) long totalSize) {
}
