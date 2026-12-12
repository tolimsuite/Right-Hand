package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.Size;

public record StoryboardShotUpdateRequest(@Size(min = 1, max = 4000) String prompt,
                                          @Min(0) @Max(3_600_000) Long durationMs,
                                          String referenceAssetId,
                                          @Size(min = 1, max = 2048) String referenceUri,
                                          @Size(max = 32) String status) {
}
