package cn.tolim.righthand.application.core.rps.voice.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Data;

@Data
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RoleVoiceBindingVO {
    private Long bindingId;

    private Long assetId;
    private Long voiceLibraryId;

    private Long personalAudioAssetId;

    private String voiceCode;
    private String voiceName;

    @MediaUrl
    private String avatarUrl;

    @MediaUrl
    private String sampleUrl;

    private String sampleText;

    private String language;

    private String gender;

    private String ageRange;
    private Boolean supportsEmotion;

    private Boolean supportsSpeed;

    private Boolean supportsPitch;

    private BigDecimal defaultSpeed;

    private BigDecimal defaultPitch;
    private BigDecimal overrideSpeed;

    private BigDecimal overridePitch;

    private String overrideEmotion;

    private Long referenceAudioId;

    @MediaUrl
    private String referenceAudioUrl;

    private Integer referenceAudioDurationMs;

    @JsonFormat(shape = JsonFormat.Shape.STRING, pattern = "yyyy-MM-dd HH:mm:ss", timezone = "GMT+8")
    private Date offlineTime;

    private Boolean offline;
}
