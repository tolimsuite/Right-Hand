package cn.tolim.righthand.application.core.asset.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonFormat;
import java.util.Date;
import lombok.Data;

@Data
public class UserComicAssetVO {

    private Long id;

    private Long userId;

    private String assetType;

    private String assetName;

    private String personalityDesc;

    private String promptText;

    @MediaUrl
    private String imageUrl;

    private String sourceType;

    private Long sortOrder;

    private String status;

    private String remark;

    @JsonFormat(pattern = "yyyy-MM-dd HH:mm:ss")
    private Date createTime;
}
