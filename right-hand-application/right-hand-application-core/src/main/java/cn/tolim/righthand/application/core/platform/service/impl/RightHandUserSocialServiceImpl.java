package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserSocial;
import cn.tolim.righthand.application.core.platform.mapper.RightHandUserSocialMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserSocialService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandUserSocialServiceImpl extends ServiceImpl<RightHandUserSocialMapper, RightHandUserSocial>
        implements IRightHandUserSocialService {
    @Autowired
    private RightHandUserSocialMapper rightHandUserSocialMapper;

    @Override
    public RightHandUserSocial selectRightHandUserSocialById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandUserSocial> selectRightHandUserSocialList(RightHandUserSocial rightHandUserSocial) {
        LambdaQueryWrapper<RightHandUserSocial> wrapper = Wrappers.lambdaQuery();
        if (rightHandUserSocial != null) {
            if (rightHandUserSocial.getUserId() != null) {
                wrapper.eq(RightHandUserSocial::getUserId, rightHandUserSocial.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandUserSocial.getPlatformSource())) {
                wrapper.eq(RightHandUserSocial::getPlatformSource, rightHandUserSocial.getPlatformSource());
            }
            if (StrUtil.isNotBlank(rightHandUserSocial.getOpenid())) {
                wrapper.eq(RightHandUserSocial::getOpenid, rightHandUserSocial.getOpenid());
            }
            if (StrUtil.isNotBlank(rightHandUserSocial.getUnionid())) {
                wrapper.eq(RightHandUserSocial::getUnionid, rightHandUserSocial.getUnionid());
            }
        }
        wrapper.orderByDesc(RightHandUserSocial::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandUserSocial(RightHandUserSocial rightHandUserSocial) {
        rightHandUserSocial.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandUserSocial) ? 1 : 0;
    }

    @Override
    public int updateRightHandUserSocial(RightHandUserSocial rightHandUserSocial) {
        rightHandUserSocial.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandUserSocial) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserSocialByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserSocialById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
