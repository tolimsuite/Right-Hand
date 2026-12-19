package cn.tolim.righthand.application.core.asset.center.vo;

import java.util.List;
import lombok.Builder;
import lombok.Data;

@Data
@Builder
public class AssetCenterEpisodeVO {

    private Long episodeId;

    private String episodeName;

    private List<AssetCenterCategoryVO> categories;
}
