package cn.tolim.righthand.application.core.voice.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.math.BigDecimal;
import java.util.Date;
import java.util.List;
import lombok.Data;

@Data
public class VoiceLibraryVO {
    private Long id;

    private Long providerId;

    private String providerName;

    private Long modelId;

    private String modelName;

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

    private List<String> characterTypes;

    private List<String> voiceStyles;

    private List<String> toneTags;

    private List<String> emotionTags;

    private Boolean supportsEmotion;

    private Boolean supportsSpeed;

    private Boolean supportsPitch;

    private BigDecimal defaultSpeed;

    private BigDecimal defaultPitch;

    private Integer sampleRate;

    private String audioFormat;

    @com.fasterxml.jackson.annotation.JsonFormat(
            shape = com.fasterxml.jackson.annotation.JsonFormat.Shape.STRING,
            pattern = "yyyy-MM-dd HH:mm:ss",
            timezone = "GMT+8")
    private Date offlineTime;

    private Integer sortOrder;

    private String status;

    private String delFlag;

    private String remark;

    private Date createTime;

    private Date updateTime;
}
