package cn.tolim.righthand.application.core.rps.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class RpsFormImageVO {
    private Long id;

    private String name;

    @MediaUrl
    private String imageUrl;

    private String sourceType;

    private Integer descriptionIndex;

    private Integer isUse;

    private String imageStatus;

    private List<String> referenceImages;
}
