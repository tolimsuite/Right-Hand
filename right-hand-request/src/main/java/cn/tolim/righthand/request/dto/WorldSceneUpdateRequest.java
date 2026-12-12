package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Size;

import java.util.Map;

public record WorldSceneUpdateRequest(@NotBlank @Size(max = 120) String name,
                                      @NotNull Map<String, Object> sceneJson,
                                      String storyboardSceneId) {
}
