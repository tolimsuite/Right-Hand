package cn.tolim.righthand.application.core.compose.dto;

import java.util.List;
import lombok.Data;

@Data
public class StoryboardComposeRequest {

    private List<Long> storyboardIds;

    private VoiceoverParam voiceover;

    private String resolution;

    private Long projectId;

    private Long episodeId;
}
