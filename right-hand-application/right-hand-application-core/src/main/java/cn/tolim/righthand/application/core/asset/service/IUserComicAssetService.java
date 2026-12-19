package cn.tolim.righthand.application.core.asset.service;

import cn.tolim.righthand.application.core.asset.dto.MergedAssetPageRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetCreateRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetDeleteRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetDetailRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetListRequest;
import cn.tolim.righthand.application.core.asset.dto.UserComicAssetUpdateRequest;
import cn.tolim.righthand.application.core.asset.vo.UserComicAssetTypeVO;
import cn.tolim.righthand.application.core.asset.vo.UserComicAssetVO;
import java.util.List;
import java.util.Map;

public interface IUserComicAssetService {

    Long createAsset(UserComicAssetCreateRequest request, Long userId);

    Map<String, Object> listAsset(UserComicAssetListRequest request, Long userId);

    Map<String, Object> pageMergedAssets(MergedAssetPageRequest request, Long userId);

    UserComicAssetVO detailAsset(UserComicAssetDetailRequest request, Long userId);

    void updateAsset(UserComicAssetUpdateRequest request, Long userId);

    void deleteAsset(UserComicAssetDeleteRequest request, Long userId);

    List<UserComicAssetTypeVO> listAllowedTypes();
}
