package cn.tolim.righthand.request.dto;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record StoryboardCreateRequest(@NotBlank @Size(max = 120) String title,
                                      @Size(max = 32) String status) {
}
