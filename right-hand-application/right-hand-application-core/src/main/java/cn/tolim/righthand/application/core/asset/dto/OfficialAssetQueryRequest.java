package cn.tolim.righthand.application.core.asset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Official asset query request")
public class OfficialAssetQueryRequest {

    private String assetType;

    private String assetName;

    @Schema(
            description = "Style category code; all or empty selects all; used only for style assets",
            example = "three_d")
    private String categoryCode;
}
