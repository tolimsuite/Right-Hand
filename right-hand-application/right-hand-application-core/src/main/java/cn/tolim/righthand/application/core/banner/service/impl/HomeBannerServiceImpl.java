package cn.tolim.righthand.application.core.banner.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.banner.dto.HomeBannerListRequest;
import cn.tolim.righthand.application.core.banner.service.IHomeBannerService;
import cn.tolim.righthand.application.core.banner.vo.HomeBannerVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandHomeBanner;
import cn.tolim.righthand.application.core.platform.service.IRightHandHomeBannerService;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class HomeBannerServiceImpl implements IHomeBannerService {
    private static final String STATUS_SHOW = "0";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String LINK_TYPE_NONE = "none";
    private static final String LINK_TYPE_EXTERNAL = "external";
    private static final String LINK_TYPE_INTERNAL = "internal";
    private static final int DEFAULT_PAGE_NUM = 1;
    private static final int DEFAULT_PAGE_SIZE = 10;
    private static final int MAX_PAGE_SIZE = 50;

    @Resource
    private IRightHandHomeBannerService rightHandHomeBannerService;

    @Override
    public IPage<HomeBannerVO> listEnabledBanners(HomeBannerListRequest request) {
        int pageNum = DEFAULT_PAGE_NUM;
        int pageSize = DEFAULT_PAGE_SIZE;
        if (Objects.nonNull(request)) {
            if (Objects.nonNull(request.getPageNum()) && request.getPageNum() >= 1) {
                pageNum = request.getPageNum();
            }
            if (Objects.nonNull(request.getPageSize()) && request.getPageSize() >= 1) {
                pageSize = Math.min(request.getPageSize(), MAX_PAGE_SIZE);
            }
        }

        Date now = new Date();
        LambdaQueryWrapper<RightHandHomeBanner> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandHomeBanner::getId,
                RightHandHomeBanner::getTitle,
                RightHandHomeBanner::getSummary,
                RightHandHomeBanner::getBannerType,
                RightHandHomeBanner::getResourceUrl,
                RightHandHomeBanner::getCoverUrl,
                RightHandHomeBanner::getLinkType,
                RightHandHomeBanner::getLinkUrl,
                RightHandHomeBanner::getSortOrder);
        wrapper.eq(RightHandHomeBanner::getStatus, STATUS_SHOW);
        wrapper.eq(RightHandHomeBanner::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.and(w -> w.isNull(RightHandHomeBanner::getStartTime).or().le(RightHandHomeBanner::getStartTime, now));
        wrapper.and(w -> w.isNull(RightHandHomeBanner::getEndTime).or().ge(RightHandHomeBanner::getEndTime, now));
        wrapper.orderByAsc(RightHandHomeBanner::getSortOrder).orderByDesc(RightHandHomeBanner::getId);

        Page<RightHandHomeBanner> page = new Page<>(pageNum, pageSize);
        IPage<RightHandHomeBanner> result = rightHandHomeBannerService.page(page, wrapper);

        List<HomeBannerVO> voList = new ArrayList<>();
        for (RightHandHomeBanner entity : result.getRecords()) {
            voList.add(toVO(entity));
        }
        Page<HomeBannerVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    private HomeBannerVO toVO(RightHandHomeBanner entity) {
        String linkType = StrUtil.isBlank(entity.getLinkType()) ? LINK_TYPE_NONE : entity.getLinkType();
        boolean hasJump = LINK_TYPE_EXTERNAL.equals(linkType) || LINK_TYPE_INTERNAL.equals(linkType);
        String linkUrl = hasJump ? entity.getLinkUrl() : null;
        return HomeBannerVO.builder()
                .id(entity.getId())
                .title(entity.getTitle())
                .summary(entity.getSummary())
                .bannerType(entity.getBannerType())
                .resourceUrl(entity.getResourceUrl())
                .coverUrl(entity.getCoverUrl())
                .linkType(linkType)
                .linkUrl(linkUrl)
                .sortOrder(entity.getSortOrder())
                .build();
    }
}
