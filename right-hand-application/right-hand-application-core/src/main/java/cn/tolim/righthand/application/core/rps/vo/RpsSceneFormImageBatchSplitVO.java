package cn.tolim.righthand.application.core.rps.vo;

import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import java.util.ArrayList;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class RpsSceneFormImageBatchSplitVO {
    private BatchOperationResultVO summary;

    @Builder.Default
    private List<RpsSceneFormImageSplitVO> results = new ArrayList<>();
}
