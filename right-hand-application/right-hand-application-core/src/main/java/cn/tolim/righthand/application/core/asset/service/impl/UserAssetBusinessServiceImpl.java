package cn.tolim.righthand.application.core.asset.service.impl;

import cn.tolim.righthand.application.core.asset.constants.UserAssetTypeConstants;
import cn.tolim.righthand.application.core.asset.dto.OfficialAssetQueryRequest;
import cn.tolim.righthand.application.core.asset.service.IUserAssetBusinessService;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicAssetService;
import cn.tolim.righthand.application.core.platform.vo.StyleCategoryVO;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class UserAssetBusinessServiceImpl implements IUserAssetBusinessService {
    @Autowired
    private IRightHandComicAssetService rightHandComicAssetService;

    @Override
    public List<RightHandComicAsset> queryOfficialAssetList(OfficialAssetQueryRequest request) {
        if (Objects.isNull(request)) {
            request = new OfficialAssetQueryRequest();
        }
        String assetType = Objects.isNull(request.getAssetType())
                ? null
                : request.getAssetType().trim();
        if (StringUtils.isNotEmpty(assetType) && !UserAssetTypeConstants.OFFICIAL_ASSET_TYPES.contains(assetType)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_asset_business_service_impl.1", assetType));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.1"));
        }
        String assetName = Objects.isNull(request.getAssetName())
                ? null
                : request.getAssetName().trim();
        String categoryCode = rightHandComicAssetService.normalizeStyleCategoryFilter(request.getCategoryCode());
        if (StringUtils.isNotEmpty(categoryCode)
                && StringUtils.isNotEmpty(assetType)
                && !Objects.equals("style", assetType)) {
            log.error(Messages.get(
                    "log.application_core.asset.service.impl.user_asset_business_service_impl.2",
                    assetType,
                    categoryCode));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_asset_business_service_impl.2"));
        }

        LambdaQueryWrapper<RightHandComicAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandComicAsset::getId,
                RightHandComicAsset::getAssetType,
                RightHandComicAsset::getAssetName,
                RightHandComicAsset::getPromptText,
                RightHandComicAsset::getImageUrl,
                RightHandComicAsset::getIsRecommended,
                RightHandComicAsset::getSortOrder);
        wrapper.eq(RightHandComicAsset::getDelFlag, "0");
        if (StringUtils.isNotEmpty(assetType)) {
            wrapper.eq(RightHandComicAsset::getAssetType, assetType);
        } else {
            wrapper.in(RightHandComicAsset::getAssetType, UserAssetTypeConstants.OFFICIAL_ASSET_TYPES);
        }
        wrapper.like(StringUtils.isNotEmpty(assetName), RightHandComicAsset::getAssetName, assetName);
        rightHandComicAssetService.applyStyleCategoryFilter(wrapper, categoryCode);
        wrapper.orderByDesc(RightHandComicAsset::getIsRecommended)
                .orderByAsc(RightHandComicAsset::getSortOrder)
                .orderByAsc(RightHandComicAsset::getId);
        List<RightHandComicAsset> result = rightHandComicAssetService.list(wrapper);
        rightHandComicAssetService.attachStyleCategories(result);
        return result;
    }

    @Override
    public List<StyleCategoryVO> listStyleCategoryOptions() {
        return rightHandComicAssetService.listStyleCategoryOptions(true);
    }
}
