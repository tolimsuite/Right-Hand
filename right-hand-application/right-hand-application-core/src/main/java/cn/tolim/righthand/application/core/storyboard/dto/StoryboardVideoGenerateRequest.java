package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.NotEmpty;
import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class StoryboardVideoGenerateRequest {
    @NotEmpty(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private List<Long> storyboardIds;

    private String modelName;

    private String videoPrompt;

    private Long baseImageRecordId;

    private String aspectRatio;

    private String resolution;

    private Integer durationSeconds;

    private Integer count;

    private Map<String, String> referenceOverrides;

    private Boolean generateAudio;

    /** Additional parameters declared by the selected model schema (settings/options/extra/etc). */
    private Map<String, Object> modelParameters;

    private List<Long> referenceAudioRecordIds;

    private List<Long> referenceAudioIds;

    private List<Long> referenceVideoRecordIds;

    private String omniReferenceTaskType;

    private String capabilityCode;

    private String outputFormat;

    private String userInputText;
}
