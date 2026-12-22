package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandHomeBanner;
import cn.tolim.righthand.application.core.platform.mapper.RightHandHomeBannerMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandHomeBannerService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RightHandHomeBannerServiceImpl extends ServiceImpl<RightHandHomeBannerMapper, RightHandHomeBanner>
        implements IRightHandHomeBannerService {
    @Override
    public RightHandHomeBanner selectRightHandHomeBannerById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandHomeBanner> selectRightHandHomeBannerList(RightHandHomeBanner rightHandHomeBanner) {
        LambdaQueryWrapper<RightHandHomeBanner> wrapper = Wrappers.lambdaQuery();
        if (rightHandHomeBanner != null) {
            if (StrUtil.isNotBlank(rightHandHomeBanner.getTitle())) {
                wrapper.like(RightHandHomeBanner::getTitle, rightHandHomeBanner.getTitle());
            }
            if (StrUtil.isNotBlank(rightHandHomeBanner.getBannerType())) {
                wrapper.eq(RightHandHomeBanner::getBannerType, rightHandHomeBanner.getBannerType());
            }
            if (StrUtil.isNotBlank(rightHandHomeBanner.getStatus())) {
                wrapper.eq(RightHandHomeBanner::getStatus, rightHandHomeBanner.getStatus());
            }
        }
        wrapper.orderByAsc(RightHandHomeBanner::getSortOrder).orderByDesc(RightHandHomeBanner::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandHomeBanner(RightHandHomeBanner rightHandHomeBanner) {
        if (StrUtil.isBlank(rightHandHomeBanner.getDelFlag())) {
            rightHandHomeBanner.setDelFlag("0");
        }
        rightHandHomeBanner.setCreateTime(DateUtils.getNowDate());
        rightHandHomeBanner.setCreateBy(SecurityUtils.getUsername());
        return this.save(rightHandHomeBanner) ? 1 : 0;
    }

    @Override
    public int updateRightHandHomeBanner(RightHandHomeBanner rightHandHomeBanner) {
        rightHandHomeBanner.setUpdateTime(DateUtils.getNowDate());
        rightHandHomeBanner.setUpdateBy(SecurityUtils.getUsername());
        return this.updateById(rightHandHomeBanner) ? 1 : 0;
    }

    @Override
    public int deleteRightHandHomeBannerByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandHomeBannerById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
