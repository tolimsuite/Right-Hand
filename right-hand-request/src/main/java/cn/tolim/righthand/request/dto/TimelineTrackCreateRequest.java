package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TimelineTrackCreateRequest(@NotBlank @Size(max = 32) String trackType,
                                         @Min(0) Integer ordinal) {
}
