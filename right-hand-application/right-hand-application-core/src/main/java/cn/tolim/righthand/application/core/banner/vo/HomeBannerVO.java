package cn.tolim.righthand.application.core.banner.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class HomeBannerVO {
    private Long id;

    private String title;

    private String summary;

    private String bannerType;

    @MediaUrl
    private String resourceUrl;

    @MediaUrl
    private String coverUrl;

    private String linkType;

    private String linkUrl;

    private Integer sortOrder;
}
