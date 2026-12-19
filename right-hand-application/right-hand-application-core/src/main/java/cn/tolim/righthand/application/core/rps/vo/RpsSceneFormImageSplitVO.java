package cn.tolim.righthand.application.core.rps.vo;

import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RpsSceneFormImageSplitVO {
    private Long sourceImageId;

    private Long assetId;

    private Long formId;

    private List<RpsFormImageDetailVO> children;
}
