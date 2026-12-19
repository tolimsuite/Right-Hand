package cn.tolim.righthand.application.core.asset.audio.dto;

import lombok.Data;

@Data
public class AudioAssetListRequest {

    private Integer pageNum;

    private Integer pageSize;

    private Long projectId;

    private Long episodeId;

    private Long storyboardId;

    private Long voiceLibraryId;

    private String voiceName;

    private String assetTitle;

    private String emotion;

    private Integer audioSource;

    private Boolean personalVoiceOnly;

    private String delFlag;
}
