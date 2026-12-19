package cn.tolim.righthand.application.core.platform.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.vo.StyleCategoryVO;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.spring.service.IService;
import java.util.List;

public interface IRightHandComicAssetService extends IService<RightHandComicAsset> {
    public RightHandComicAsset selectRightHandComicAssetById(Long id);

    public List<RightHandComicAsset> selectRightHandComicAssetList(RightHandComicAsset rightHandComicAsset);

    public int insertRightHandComicAsset(RightHandComicAsset rightHandComicAsset);

    public int updateRightHandComicAsset(RightHandComicAsset rightHandComicAsset);

    public int deleteRightHandComicAssetByIds(Long[] ids);

    public int deleteRightHandComicAssetById(Long id);

    String normalizeStyleCategoryFilter(String categoryCode);

    void applyStyleCategoryFilter(LambdaQueryWrapper<RightHandComicAsset> wrapper, String categoryCode);

    void attachStyleCategories(List<RightHandComicAsset> assets);

    List<StyleCategoryVO> listStyleCategoryOptions(boolean includeAll);
}
