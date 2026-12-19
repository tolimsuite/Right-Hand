package cn.tolim.righthand.application.core.asset.audio.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Data;

@Data
public class AudioAssetVO {

    private Long id;

    private Long userId;

    private Long projectId;

    private Long episodeId;

    private Long storyboardId;

    private Long audioRecordId;

    private Long mediaTaskId;

    @MediaUrl
    private String audioUrl;

    private Integer durationMs;

    @MediaUrl
    private String avatarUrl;

    private Long fileSize;

    private String audioFormat;

    private Integer sampleRate;

    private String ttsText;

    private Long voiceLibraryId;

    private Long voiceModelId;

    private String voiceCode;

    private String voiceName;

    private String emotion;

    private Integer speechRate;

    private Integer loudnessRate;

    private Integer pitch;

    private Integer audioSource;

    private String assetTitle;

    private String remark;

    private String delFlag;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
