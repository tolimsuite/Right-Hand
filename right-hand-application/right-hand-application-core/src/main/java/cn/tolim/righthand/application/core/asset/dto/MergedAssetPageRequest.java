package cn.tolim.righthand.application.core.asset.dto;

import io.swagger.v3.oas.annotations.media.Schema;
import lombok.Data;

@Data
@Schema(description = "个人与官方素材合并分页请求")
public class MergedAssetPageRequest {

    private String assetType;

    private String keyword;

    @Schema(description = "风格分类代码；all或空表示全部，仅用于风格素材", example = "comic_drama")
    private String categoryCode;

    private Integer pageNum;

    private Integer pageSize;
}
