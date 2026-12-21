package cn.tolim.righthand.application.core.asset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "Merged pagination request for personal and official assets")
public class MergedAssetPageRequest {

    private String assetType;

    private String keyword;

    @Schema(
            description = "Style category code; all or empty selects all; used only for style assets",
            example = "comic_drama")
    private String categoryCode;

    private Integer pageNum;

    private Integer pageSize;
}
