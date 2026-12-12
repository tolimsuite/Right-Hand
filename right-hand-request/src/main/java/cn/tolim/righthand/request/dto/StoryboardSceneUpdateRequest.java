package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Size;

import java.util.Map;

public record StoryboardSceneUpdateRequest(@Size(min = 1, max = 160) String title,
                                           @Size(min = 1, max = 2000) String summary,
                                           Map<String, Object> shotJson) {
}
