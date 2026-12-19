package cn.tolim.righthand.application.core.storyboard.vo;

import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class StoryboardSpeakerVoiceVO {

    private String roleName;

    private Long assetId;

    private boolean voiceBound;

    private Long voiceLibraryId;

    private String voiceCode;

    private String voiceName;
}
