package cn.tolim.righthand.application.core.storyboard.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StoryboardVO {

    private Long id;
    private Long projectId;
    private Long episodeId;
    private Long sortOrder;

    private String title;

    private String storyScript;

    private String dialogueText;

    private String subtitleText;

    private String voiceType;

    private List<String> speakerRoles;

    private List<StoryboardSpeakerVoiceVO> speakerVoices;

    private String audioStatus;

    private Long finalImageId;
    private Long finalVideoId;
    private Long finalAudioId;

    @MediaUrl
    private String finalImageUrl;

    @MediaUrl
    private String finalVideoUrl;

    @MediaUrl
    private String finalComposeVideoUrl;

    private List<StoryboardRefImageVO> referenceImages;

    private String imagePrompt;

    private java.util.List<cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageReference>
            scriptImageReferences;

    private java.util.List<cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageReference>
            imagePromptReferences;

    private String videoPrompt;

    private String videoPromptImage;

    private String gridType;

    private Integer recommendedDurationSeconds;

    private String recommendedDurationSource;

    private String recommendedDurationDescription;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
