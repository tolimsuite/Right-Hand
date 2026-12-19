package cn.tolim.righthand.application.core.voice.vo;

import java.util.List;
import java.util.Map;
import lombok.Data;

@Data
public class VoiceTagBundleVO {
    private List<VoiceTagItemVO> characterTypes;

    private List<VoiceTagItemVO> voiceStyles;

    private List<VoiceTagItemVO> toneTags;

    private List<VoiceTagItemVO> emotionTags;

    private Map<String, List<VoiceEnumItemVO>> enums;
}
