package cn.tolim.righthand.application.core.audit.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AuditEpisodeListVO {

    private Long id;

    private Long projectId;

    private String projectType;

    private String projectTypeDesc;

    private Long episodeNo;

    private String comicTitle;

    @MediaUrl
    private String comicCoverUrl;

    private Long userId;

    private Integer status;

    private String statusReason;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
