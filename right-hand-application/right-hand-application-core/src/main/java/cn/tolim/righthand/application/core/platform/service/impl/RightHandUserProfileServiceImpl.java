package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserProfile;
import cn.tolim.righthand.application.core.platform.domain.vo.RightHandUserProfileVo;
import cn.tolim.righthand.application.core.platform.mapper.RightHandUserProfileMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserProfileService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandUserProfileServiceImpl extends ServiceImpl<RightHandUserProfileMapper, RightHandUserProfile>
        implements IRightHandUserProfileService {
    @Autowired
    private RightHandUserProfileMapper rightHandUserProfileMapper;

    @Override
    public RightHandUserProfile selectRightHandUserProfileById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandUserProfile> selectRightHandUserProfileList(RightHandUserProfile rightHandUserProfile) {
        LambdaQueryWrapper<RightHandUserProfile> wrapper = Wrappers.lambdaQuery();
        if (rightHandUserProfile != null) {
            if (rightHandUserProfile.getUserId() != null) {
                wrapper.eq(RightHandUserProfile::getUserId, rightHandUserProfile.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandUserProfile.getMemberLevel())) {
                wrapper.eq(RightHandUserProfile::getMemberLevel, rightHandUserProfile.getMemberLevel());
            }
        }
        wrapper.orderByDesc(RightHandUserProfile::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandUserProfile(RightHandUserProfile rightHandUserProfile) {
        rightHandUserProfile.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandUserProfile) ? 1 : 0;
    }

    @Override
    public int updateRightHandUserProfile(RightHandUserProfile rightHandUserProfile) {
        rightHandUserProfile.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandUserProfile) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserProfileByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserProfileById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }

    @Override
    public RightHandUserProfile getByUserId(Long userId) {
        if (userId == null) {
            return null;
        }
        LambdaQueryWrapper<RightHandUserProfile> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandUserProfile::getUserId, userId).last("limit 1");
        return this.getOne(wrapper);
    }

    @Override
    public RightHandUserProfile getAccountBalanceByUserId(Long userId) {
        if (Objects.isNull(userId)) {
            return null;
        }
        LambdaQueryWrapper<RightHandUserProfile> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                        RightHandUserProfile::getBalance,
                        RightHandUserProfile::getFrozenBalance,
                        RightHandUserProfile::getTotalConsumption)
                .eq(RightHandUserProfile::getUserId, userId)
                .eq(RightHandUserProfile::getDelFlag, "0")
                .last("limit 1");
        return this.getOne(wrapper);
    }

    @Override
    public List<RightHandUserProfileVo> selectUserProfileVoList(RightHandUserProfileVo query) {
        return rightHandUserProfileMapper.selectUserProfileVoList(query);
    }
}
