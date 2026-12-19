package cn.tolim.righthand.application.core.voice.dto;

import lombok.Data;

@Data
public class VoiceLibraryListRequest {
    private Integer pageNum;

    private Integer pageSize;

    private Long providerId;

    private Long modelId;

    private String language;

    private String gender;

    private String ageRange;

    private String status;

    private String delFlag;

    private String voiceName;

    private String voiceCode;

    private String characterType;

    private String voiceStyle;

    private String toneTag;

    private String emotionTag;
}
