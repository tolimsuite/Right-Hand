package cn.tolim.righthand.application.core.rps.dto;

import cn.tolim.righthand.application.core.rps.vo.RpsAssetVO;
import java.util.List;
import lombok.AllArgsConstructor;
import lombok.Builder;
import lombok.Data;
import lombok.NoArgsConstructor;

@Data
@Builder
@NoArgsConstructor
@AllArgsConstructor
public class AssetExtractTaskVO {
    private Long taskId;

    private String status;

    private Integer totalCount;

    private List<RpsAssetVO> assets;

    private String resultData;

    private String errorMessage;

    private Integer totalBatches;

    private Integer totalShots;

    private Long chainChildTaskId;

    private List<Long> chainChildTaskIds;

    private String chainChildTaskType;

    private String warning;
}
