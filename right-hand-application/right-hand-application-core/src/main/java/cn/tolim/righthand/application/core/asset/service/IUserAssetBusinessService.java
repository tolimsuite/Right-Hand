package cn.tolim.righthand.application.core.asset.service;

import cn.tolim.righthand.application.core.asset.dto.OfficialAssetQueryRequest;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.vo.StyleCategoryVO;
import java.util.List;

public interface IUserAssetBusinessService {
    List<RightHandComicAsset> queryOfficialAssetList(OfficialAssetQueryRequest request);

    List<StyleCategoryVO> listStyleCategoryOptions();
}
