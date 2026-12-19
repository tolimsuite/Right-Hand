package cn.tolim.righthand.application.core.audit.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuditMovieDetailVO {

    private Long id;

    private Long userId;

    private String authorNickname;

    private String projectName;

    private String publishedProjectName;

    private String projectDesc;

    private String publishedProjectDesc;

    private String projectType;

    private String projectTypeDesc;

    @MediaUrl
    private String coverUrl;

    @MediaUrl
    private String publishedCoverUrl;

    private Boolean metadataChanged;

    private String aspectRatio;

    private String scriptType;

    private String videoStyleType;

    private String videoStyleValue;

    private String defaultGenMode;

    private String defaultCreationMode;

    private Integer status;

    private String statusReason;

    private String isPublic;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;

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
