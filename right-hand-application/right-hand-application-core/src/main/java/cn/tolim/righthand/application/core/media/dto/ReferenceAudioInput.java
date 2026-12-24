package cn.tolim.righthand.application.core.media.dto;

import com.fasterxml.jackson.annotation.JsonIgnore;
import lombok.Data;

@Data
public class ReferenceAudioInput {
    public static final String SOURCE_VOICE_SAMPLE = "VOICE_SAMPLE";
    public static final String SOURCE_PERSONAL_VOICE = "PERSONAL_VOICE";

    public static final String SOURCE_AUDIO_RECORD = "AUDIO_RECORD";

    public static final String SOURCE_UPLOAD = "UPLOAD";

    private Integer index;

    private String name;

    private String sourceType;

    private Long assetId;

    private Long bindingId;

    private Long personalAudioAssetId;

    private Long voiceLibraryId;

    private Long audioRecordId;

    private Long referenceAudioId;

    private String voiceName;

    private String sampleUrl;

    private String format;

    private Integer durationMs;

    private Long fileSize;

    @JsonIgnore
    public boolean isExplicit() {
        return SOURCE_AUDIO_RECORD.equals(sourceType)
                || SOURCE_UPLOAD.equals(sourceType)
                || SOURCE_PERSONAL_VOICE.equals(sourceType);
    }
}
