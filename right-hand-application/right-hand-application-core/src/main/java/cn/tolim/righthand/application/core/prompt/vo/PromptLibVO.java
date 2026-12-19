package cn.tolim.righthand.application.core.prompt.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class PromptLibVO {

    private Long id;

    private Long userId;

    private String promptType;

    private String promptName;

    private String promptContent;

    @MediaUrl
    private String coverUrl;

    private Long sortOrder;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date updateTime;
}
