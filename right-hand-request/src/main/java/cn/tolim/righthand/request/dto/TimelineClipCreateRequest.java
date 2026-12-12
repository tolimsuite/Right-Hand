package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

public record TimelineClipCreateRequest(String assetId,
                                        @NotNull @Min(0) Long startMs,
                                        @NotNull @Min(1) Long endMs,
                                        @Min(0) Long offsetMs,
                                        @Size(min = 1, max = 4000) String subtitleText) {
}
