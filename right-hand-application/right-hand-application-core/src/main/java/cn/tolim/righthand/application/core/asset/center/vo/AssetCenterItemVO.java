package cn.tolim.righthand.application.core.asset.center.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AssetCenterItemVO {

    private Long id;

    private String categoryCode;

    private String categoryName;

    private String name;

    @MediaUrl
    private String mediaUrl;

    private Long projectId;

    private Long episodeId;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
