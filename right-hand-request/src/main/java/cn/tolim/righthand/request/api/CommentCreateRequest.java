package cn.tolim.righthand.request.api;

import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.Size;

public record CommentCreateRequest(String nodeId,
                                   String parentId,
                                   @NotBlank @Size(max = 128) String authorId,
                                   @NotBlank @Size(max = 4000) String body) {
}
