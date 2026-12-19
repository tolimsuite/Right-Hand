package cn.tolim.righthand.application.core.rps.vo;

import cn.tolim.righthand.communal.integration.oss.annotation.MediaUrl;
import com.fasterxml.jackson.annotation.JsonInclude;
import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
@JsonInclude(JsonInclude.Include.NON_NULL)
public class RpsFormVO {

    private Long id;

    private String assetType;

    private String name;

    private String changeReason;

    private String createSource;

    @MediaUrl
    private String imageUrl;

    private String visualDescStatus;

    private Boolean canAutoGenerateImage;

    private Integer promptVariantCount;

    private Integer imageCount;

    private Long currentImageId;

    private List<RpsFormImageVO> images;
    private String descriptions;

    private String prompt;

    private Integer appearanceId;
    private String summary;

    private String introduction;
    private Integer hasCrowd;

    private String crowdDescription;

    private List<String> availableSlots;
}
