package cn.tolim.righthand.application.core.asset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "官方素材查询请求")
public class OfficialAssetQueryRequest {

    private String assetType;

    private String assetName;

    @Schema(description = "风格分类代码；all或空表示全部，仅用于风格素材", example = "three_d")
    private String categoryCode;
}
