package cn.tolim.righthand.application.core.storyboard.dto;

import java.util.List;
import lombok.Data;

@Data
public class StoryboardVideoGenerateVO {
    private Long taskId;

    private String status;

    private String modelName;

    private Integer totalShots;

    private Integer countPerShot;

    private Integer totalSubtasks;

    private List<ShotResult> items;

    @Data
    public static class ShotResult {
        private Long storyboardId;

        private Boolean accepted;

        private String reason;

        public ShotResult() {}

        public ShotResult(Long storyboardId, Boolean accepted, String reason) {
            this.storyboardId = storyboardId;
            this.accepted = accepted;
            this.reason = reason;
        }
    }
}
