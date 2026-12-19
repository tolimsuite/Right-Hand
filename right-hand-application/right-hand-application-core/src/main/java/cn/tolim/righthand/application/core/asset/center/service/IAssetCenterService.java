package cn.tolim.righthand.application.core.asset.center.service;

import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterCategoryTreeRequest;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterDetailRequest;
import cn.tolim.righthand.application.core.asset.center.dto.AssetCenterListRequest;
import cn.tolim.righthand.application.core.asset.center.vo.AssetCenterDetailVO;
import java.util.Map;

public interface IAssetCenterService {

    Map<String, Object> categoryTree(AssetCenterCategoryTreeRequest request, Long userId);

    Map<String, Object> listAssets(AssetCenterListRequest request, Long userId);

    AssetCenterDetailVO detail(AssetCenterDetailRequest request, Long userId);
}
