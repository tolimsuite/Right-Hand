package cn.tolim.righthand.application.core.notice.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class NoticeListItemVO {
    private Long id;

    private String title;

    private String description;

    @MediaUrl
    private String imageUrl;

    private Boolean isVideo;

    @MediaUrl
    private String videoUrl;

    private String noticeType;

    private Boolean isTop;

    private Integer sortOrder;

    private Long viewCount;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date publishTime;
}
