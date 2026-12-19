package cn.tolim.righthand.application.core.compose.dto;

import java.util.List;
import lombok.Data;

@Data
public class VoiceoverParam {

    private Long voiceModelId;

    private Long voiceLibraryId;

    private String timbreCode;

    private List<String> ttsTexts;

    private List<Long> voiceLibraryIds;
}
