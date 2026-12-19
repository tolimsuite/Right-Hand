package cn.tolim.righthand.application.core.voice.vo;

import lombok.Data;

@Data
public class RemoteVoiceVO {
    private String voiceCode;

    private String voiceName;

    private String description;

    private Boolean exists;
}
