package cn.tolim.righthand.application.core.asset.center.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import java.util.Map;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AssetCenterDetailVO {

    private Long id;

    private String categoryCode;

    private String categoryName;

    private String name;

    private Long projectId;

    private Long episodeId;

    @MediaUrl
    private String imageUrl;

    @MediaUrl
    private String videoUrl;

    @MediaUrl
    private String audioUrl;

    @MediaUrl
    private String coverUrl;

    private Map<String, Object> content;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
