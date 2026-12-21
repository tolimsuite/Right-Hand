package cn.tolim.righthand.application.core.asset.dto;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import jakarta.validation.constraints.NotBlank;
import lombok.Data;

@Data
public class UserComicAssetCreateRequest {

    private String assetType;

    private String assetName;

    private String personalityDesc;

    private String promptText;

    @NotBlank(message = "{validation.application_core.asset.dto.user_comic_asset_create_request.1}")
    @MediaUrl
    private String imageUrl;

    private String remark;
}
