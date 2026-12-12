package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record StoryboardSceneCreateRequest(@NotBlank @Size(max = 160) String title,
                                           @Size(min = 1, max = 2000) String summary,
                                           @NotNull Map<String, Object> shotJson) {
}
