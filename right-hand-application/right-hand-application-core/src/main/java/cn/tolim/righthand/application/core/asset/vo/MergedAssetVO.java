package cn.tolim.righthand.application.core.asset.vo;

import cn.tolim.righthand.application.core.platform.vo.StyleCategoryVO;
import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import io.swagger.v3.oas.annotations.media.Schema;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@Schema(description = "个人与官方素材合并列表项")
public class MergedAssetVO {

    private Long id;

    private String sourceFlag;

    private String assetType;

    private String assetName;

    private String promptText;

    @MediaUrl
    private String imageUrl;

    private List<StyleCategoryVO> categories;

    private Boolean isRecommended;

    private Long sortOrder;
}
