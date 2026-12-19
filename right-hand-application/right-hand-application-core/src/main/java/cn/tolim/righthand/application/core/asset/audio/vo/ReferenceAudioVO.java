package cn.tolim.righthand.application.core.asset.audio.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Data;

@Data
public class ReferenceAudioVO {

    private Long id;

    private Long userId;

    private Long projectId;

    private Long episodeId;

    private String audioName;

    @MediaUrl
    private String audioUrl;

    private Integer durationMs;

    private String audioFormat;

    private Long fileSize;

    private String status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
