package cn.tolim.righthand.application.core.audit.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuditEpisodeDetailVO {

    private Long id;

    private Long projectId;

    private String projectName;

    private String projectType;

    private String projectTypeDesc;

    private String projectDesc;

    private Long userId;

    private String authorNickname;

    private Long episodeNo;

    private String comicTitle;

    private String publishedComicTitle;

    private String comicDesc;

    private String publishedComicDesc;

    @MediaUrl
    private String comicCoverUrl;

    @MediaUrl
    private String publishedComicCoverUrl;

    private Boolean metadataChanged;

    private String genMode;

    private String creationMode;

    private String aspectRatio;

    private String scriptType;

    private String videoStyleType;

    private String videoStyleValue;

    private Integer status;

    private String statusReason;

    @MediaUrl
    private String finalVideoUrl;

    @MediaUrl
    private String pendingVideoUrl;

    @MediaUrl
    private String finalCoverUrl;

    private Integer exportStatus;

    private Boolean hasVideo;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
