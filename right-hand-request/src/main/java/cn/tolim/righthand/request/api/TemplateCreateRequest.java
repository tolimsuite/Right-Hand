package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record TemplateCreateRequest(@NotBlank String sourceCanvasId,
                                    @NotBlank @Size(max = 120) String name,
                                    @Size(min = 1, max = 2000) String description,
                                    @Size(min = 1, max = 64) String category) {
}
