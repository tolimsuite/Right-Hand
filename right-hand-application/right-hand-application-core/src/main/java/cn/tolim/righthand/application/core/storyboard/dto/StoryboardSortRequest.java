package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardSortRequest {

    @NotEmpty(message = "排序列表不能为空")
    private List<Long> sortedIds;
}
