package cn.tolim.righthand.application.core.platform.domain.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
public class RightHandPublishItemVo implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private Long userId;

    private String nickName;

    private String email;

    private String phonenumber;

    private String projectName;

    private String projectType;

    private String projectDesc;

    @MediaUrl
    private String coverUrl;

    private Integer status;

    private String statusReason;

    private String isPublic;

    private String allowPreview;

    private String allowCopy;

    private Long sourceProjectId;

    private String copyLabel;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
