package cn.tolim.righthand.application.core.project.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PublicProjectDetailVO {

    private Long id;

    private String projectName;

    private String authorNickname;

    private String projectType;

    @MediaUrl
    private String coverUrl;

    @MediaUrl
    private String finalVideoUrl;

    @MediaUrl
    private String previewVideoUrl;

    private Integer mediaWidth;

    private Integer mediaHeight;

    private String aspectRatio;

    private String ratioSource;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;

    private String projectDesc;

    private String videoStyleType;

    private Integer episodeCount;

    private List<PublicEpisodeVO> episodes;

    private Boolean allowPreview;

    private Boolean allowCopy;

    private Boolean canViewProjectContent;

    private String viewProjectContentReasonCode;

    private Boolean canCopyProject;

    private String copyProjectReasonCode;

    private Boolean copyRequiresLogin;

    private String copyLabel;
}
