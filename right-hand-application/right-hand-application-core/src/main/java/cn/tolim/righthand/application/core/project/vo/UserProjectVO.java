package cn.tolim.righthand.application.core.project.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class UserProjectVO {

    private Long id;

    private String projectName;

    private String projectDesc;

    private String projectType;

    @MediaUrl
    private String coverUrl;

    private String aspectRatio;

    private String scriptType;

    private String videoStyleType;

    private String videoStyleValue;

    private String styleSource;

    private Long styleAssetId;

    private Boolean styleLocked;

    private String defaultGenMode;

    private String defaultCreationMode;

    private Integer currentStep;

    private Integer status;

    private String statusReason;

    private String isPublic;

    private Boolean allowPreview;

    private Boolean allowCopy;

    private Long publishedSnapshotId;

    private Long sourceProjectId;

    private Long sourceSnapshotId;

    private String copyLabel;

    private Long copyCount;

    private Long episodeEditorId;

    @MediaUrl
    private String finalVideoUrl;

    @MediaUrl
    private String pendingVideoUrl;

    private Integer exportStatus;

    private Long episodeCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
