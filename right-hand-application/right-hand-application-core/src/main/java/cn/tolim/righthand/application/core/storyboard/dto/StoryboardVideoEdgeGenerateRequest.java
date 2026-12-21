package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import lombok.Data;

@Data
public class StoryboardVideoEdgeGenerateRequest {
    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private List<Long> storyboardIds;

    private List<EdgeShotItem> items;

    private String modelName;

    private String videoPrompt;

    private String aspectRatio;

    private String resolution;

    private Integer durationSeconds;

    private Integer count;

    private Boolean generateAudio;

    private String userInputText;

    @Data
    public static class EdgeShotItem {
        private Long storyboardId;

        private String firstImageUrl;

        private Long firstImageRecordId;

        private String lastImageUrl;

        private Long lastImageRecordId;

        private List<Long> referenceAudioRecordIds;

        private List<Long> referenceAudioIds;
    }
}
