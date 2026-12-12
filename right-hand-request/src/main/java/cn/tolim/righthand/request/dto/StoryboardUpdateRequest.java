package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.Size;

public record StoryboardUpdateRequest(@Size(min = 1, max = 120) String title,
                                      @Size(min = 1, max = 32) String status) {
}
