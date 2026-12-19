package cn.tolim.righthand.application.core.voice.vo;

import lombok.Data;

@Data
public class VoiceEnumItemVO {
    private String code;

    private String name;

    public VoiceEnumItemVO() {}

    public VoiceEnumItemVO(String code, String name) {
        this.code = code;
        this.name = name;
    }
}
