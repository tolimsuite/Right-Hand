package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandUserComicAsset;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandUserComicAssetService extends IService<RightHandUserComicAsset> {
    public RightHandUserComicAsset selectRightHandUserComicAssetById(Long id);

    public List<RightHandUserComicAsset> selectRightHandUserComicAssetList(
            RightHandUserComicAsset rightHandUserComicAsset);

    public int insertRightHandUserComicAsset(RightHandUserComicAsset rightHandUserComicAsset);

    public int updateRightHandUserComicAsset(RightHandUserComicAsset rightHandUserComicAsset);

    public int deleteRightHandUserComicAssetByIds(Long[] ids);

    public int deleteRightHandUserComicAssetById(Long id);
}
