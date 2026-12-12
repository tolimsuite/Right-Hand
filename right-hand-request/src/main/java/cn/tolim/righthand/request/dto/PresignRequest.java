package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;

public record PresignRequest(@Min(1) @Max(3600) Integer ttlSeconds) {
}
