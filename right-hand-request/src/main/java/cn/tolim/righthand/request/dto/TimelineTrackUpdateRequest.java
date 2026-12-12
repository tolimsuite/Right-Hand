package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record TimelineTrackUpdateRequest(@Size(min = 1, max = 32) String trackType,
                                         @Min(0) Integer ordinal) {
}
