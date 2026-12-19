package cn.tolim.righthand.application.core.storyboard.dto;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StoryboardMultiViewGridImageGenerateVO {
    private Long taskId;

    private String status;
}
