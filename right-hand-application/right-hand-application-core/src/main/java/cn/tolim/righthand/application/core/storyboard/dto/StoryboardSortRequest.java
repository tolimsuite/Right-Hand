package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardSortRequest {

    @NotEmpty(message = "{validation.application_core.storyboard.dto.storyboard_sort_request.1}")
    private List<Long> sortedIds;
}
