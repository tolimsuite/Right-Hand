package cn.tolim.righthand.application.core.asset.center.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AssetCenterProjectVO {

    private Long projectId;

    private String projectName;

    private String projectType;

    private List<AssetCenterEpisodeVO> episodes;
}
