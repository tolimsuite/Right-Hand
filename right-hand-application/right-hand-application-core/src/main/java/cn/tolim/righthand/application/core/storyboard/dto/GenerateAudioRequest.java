package cn.tolim.righthand.application.core.storyboard.dto;

import jakarta.validation.constraints.Max;
import jakarta.validation.constraints.Min;
import jakarta.validation.constraints.NotBlank;
import jakarta.validation.constraints.NotNull;
import jakarta.validation.constraints.Pattern;
import lombok.Data;

@Data
public class GenerateAudioRequest {

    @NotNull(message = "{validation.application_core.rps.dto.storyboard_video_prompt_manual_request.1}")
    private Long storyboardId;

    @NotBlank(message = "{validation.application_core.storyboard.dto.generate_audio_request.1}")
    private String ttsText;

    private Long voiceModelId;

    private String timbreCode;

    private Long voiceLibraryId;

    private String emotion;

    @Min(value = 1, message = "{validation.application_core.storyboard.dto.generate_audio_request.2}")
    @Max(value = 5, message = "{validation.application_core.storyboard.dto.generate_audio_request.2}")
    private Integer emotionScale;

    @Min(value = -50, message = "{validation.application_core.storyboard.dto.generate_audio_request.3}")
    @Max(value = 100, message = "{validation.application_core.storyboard.dto.generate_audio_request.3}")
    private Integer speechRate;

    @Min(value = -50, message = "{validation.application_core.storyboard.dto.generate_audio_request.4}")
    @Max(value = 100, message = "{validation.application_core.storyboard.dto.generate_audio_request.4}")
    private Integer loudnessRate;

    @Min(value = -12, message = "{validation.application_core.storyboard.dto.generate_audio_request.5}")
    @Max(value = 12, message = "{validation.application_core.storyboard.dto.generate_audio_request.5}")
    private Integer pitch;

    @Pattern(
            regexp = "(?i)mp3|wav|pcm|ogg_opus|opus|flac",
            message = "{validation.application_core.storyboard.dto.generate_audio_request.6}")
    private String audioFormat;

    @Min(value = 8000, message = "{validation.application_core.storyboard.dto.generate_audio_request.7}")
    @Max(value = 48000, message = "{validation.application_core.storyboard.dto.generate_audio_request.7}")
    private Integer sampleRate;
}
