package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record TimelineClipUpdateRequest(String assetId,
                                        @Min(0) Long startMs,
                                        @Min(1) Long endMs,
                                        @Min(0) Long offsetMs,
                                        @Size(min = 1, max = 4000) String subtitleText) {
}
