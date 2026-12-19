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

    @NotBlank(message = "请上传图片")
    @MediaUrl
    private String imageUrl;

    private String remark;
}
