package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotNull;
import lombok.Data;

@Data
public class StoryboardSaveRequest {

    @NotNull(message = "分镜ID不能为空")
    private Long id;

    private String title;

    private String storyScript;

    private java.util.List<StoryboardImageReference> scriptImageReferences;

    private String dialogueText;

    private Integer sortOrder;
}
