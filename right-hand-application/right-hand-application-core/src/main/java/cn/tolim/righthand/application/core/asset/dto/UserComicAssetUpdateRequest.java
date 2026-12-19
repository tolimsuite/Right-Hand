package cn.tolim.righthand.application.core.asset.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Data;

@Data
public class UserComicAssetUpdateRequest {

    private Long id;

    private String assetName;

    private String personalityDesc;

    private String promptText;

    @MediaUrl
    private String imageUrl;

    private String remark;
}
