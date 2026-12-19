package cn.tolim.righthand.application.core.storyboard.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.math.BigDecimal;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class GenRecordVO {

    private Long id;

    private String displayName;

    private Long storyboardId;

    private String genType;

    @MediaUrl
    private String fileUrl;

    private Long modelId;

    private String userInputText;

    private Long baseImageId;

    private Long firstImageId;

    private Long lastImageId;

    private Long videoDuration;

    private String soundDesc;

    private BigDecimal costCredits;

    private Integer isSelected;

    private Long taskId;

    private String status;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
