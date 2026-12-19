package cn.tolim.righthand.application.core.episode.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UserEpisodeVO {

    private Long id;

    private Long projectId;

    private Long episodeNo;

    private String comicTitle;

    private String comicDesc;

    @MediaUrl
    private String comicCoverUrl;

    private String aspectRatio;

    private String scriptType;

    private String videoStyleType;

    private String videoStyleValue;

    private String genMode;

    private String creationMode;

    private Integer status;

    private String statusReason;

    private Long episodeEditorId;

    @MediaUrl
    private String finalVideoUrl;

    @MediaUrl
    private String pendingVideoUrl;

    private Integer exportStatus;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
