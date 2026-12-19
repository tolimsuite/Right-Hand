package cn.tolim.righthand.application.core.platform.domain.vo;

import com.fasterxml.jackson.annotation.JsonFormat;
import java.io.Serializable;
import java.util.Date;
import lombok.Data;

@Data
public class RightHandPublicProjectVo implements Serializable {
    private static final long serialVersionUID = 1L;

    private Long id;

    private Long userId;

    private String authorNickname;

    private String projectName;

    private String projectType;

    private String projectDesc;

    private String coverUrl;

    private String aspectRatio;

    private Integer status;

    private String allowPreview;

    private String allowCopy;

    private Long publishedSnapshotId;

    private String copyLabel;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;
}
