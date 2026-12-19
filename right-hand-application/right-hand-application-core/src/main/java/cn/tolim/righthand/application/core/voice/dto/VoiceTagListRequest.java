package cn.tolim.righthand.application.core.voice.dto;

import lombok.Data;

@Data
public class VoiceTagListRequest {
    private Integer pageNum;

    private Integer pageSize;

    private String tagType;

    private String tagCode;

    private String tagName;

    private String status;

    private String delFlag;
}
