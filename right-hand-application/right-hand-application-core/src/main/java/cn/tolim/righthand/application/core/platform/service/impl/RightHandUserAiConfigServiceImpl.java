package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandUserAiConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandUserAiConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandUserAiConfigService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandUserAiConfigServiceImpl extends ServiceImpl<RightHandUserAiConfigMapper, RightHandUserAiConfig>
        implements IRightHandUserAiConfigService {
    @Autowired
    private RightHandUserAiConfigMapper rightHandUserAiConfigMapper;

    @Override
    public RightHandUserAiConfig selectRightHandUserAiConfigById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandUserAiConfig> selectRightHandUserAiConfigList(RightHandUserAiConfig rightHandUserAiConfig) {
        LambdaQueryWrapper<RightHandUserAiConfig> wrapper = Wrappers.lambdaQuery();
        if (rightHandUserAiConfig != null) {
            if (rightHandUserAiConfig.getUserId() != null) {
                wrapper.eq(RightHandUserAiConfig::getUserId, rightHandUserAiConfig.getUserId());
            }
            if (rightHandUserAiConfig.getProviderId() != null) {
                wrapper.eq(RightHandUserAiConfig::getProviderId, rightHandUserAiConfig.getProviderId());
            }
            if (StrUtil.isNotBlank(rightHandUserAiConfig.getIsEnable())) {
                wrapper.eq(RightHandUserAiConfig::getIsEnable, rightHandUserAiConfig.getIsEnable());
            }
        }
        wrapper.orderByDesc(RightHandUserAiConfig::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandUserAiConfig(RightHandUserAiConfig rightHandUserAiConfig) {
        rightHandUserAiConfig.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandUserAiConfig) ? 1 : 0;
    }

    @Override
    public int updateRightHandUserAiConfig(RightHandUserAiConfig rightHandUserAiConfig) {
        rightHandUserAiConfig.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandUserAiConfig) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserAiConfigByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandUserAiConfigById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
