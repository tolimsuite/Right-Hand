package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;

import java.util.Map;

public record MediaTaskRequest(@NotBlank String canvasId,
                               @NotBlank String capability,
                               @NotBlank String prompt,
                               String modelId,
                               Map<String, Object> options,
                               Boolean async) {
}
