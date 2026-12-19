package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardDeleteRequest {

    @NotEmpty(message = "分镜ID不能为空")
    private List<Long> ids;
}
