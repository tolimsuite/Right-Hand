package cn.tolim.righthand.application.core.rps.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RpsFormImageDetailVO {
    private Long id;
    private Long formId;

    private String formName;

    private Long assetId;

    private String assetName;

    private String assetType;

    private Long projectId;

    private Long episodeId;
    private String name;

    @MediaUrl
    private String imageUrl;

    private String sourceType;

    private String promptText;

    private Integer descriptionIndex;

    private Integer isUse;

    private String imageStatus;

    private String failReason;

    private List<String> referenceImages;

    private Integer sortOrder;

    private Boolean canSplit;
}
