package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.PositiveOrZero;

import java.util.Map;

public record CreateTaskRequest(@NotBlank String canvasId,
                                @NotBlank String prompt,
                                @NotNull @PositiveOrZero Long canvasVersion,
                                String providerId,
                                String modelId,
                                Map<String, Object> options) {
}
