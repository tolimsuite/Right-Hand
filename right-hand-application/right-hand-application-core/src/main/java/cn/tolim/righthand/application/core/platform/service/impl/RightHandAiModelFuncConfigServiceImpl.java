package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModelFuncConfig;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiModelFuncConfigMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelFuncConfigService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandAiModelFuncConfigServiceImpl
        extends ServiceImpl<RightHandAiModelFuncConfigMapper, RightHandAiModelFuncConfig>
        implements IRightHandAiModelFuncConfigService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "2";
    private static final String STATUS_DISABLED = "1";

    @Autowired
    private RightHandAiModelFuncConfigMapper rightHandAiModelFuncConfigMapper;

    @Override
    public RightHandAiModelFuncConfig selectRightHandAiModelFuncConfigById(Long id) {
        return this.getOne(
                Wrappers.<RightHandAiModelFuncConfig>lambdaQuery()
                        .eq(RightHandAiModelFuncConfig::getId, id)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"),
                false);
    }

    @Override
    public List<RightHandAiModelFuncConfig> selectRightHandAiModelFuncConfigList(
            RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        LambdaQueryWrapper<RightHandAiModelFuncConfig> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_NORMAL);
        if (rightHandAiModelFuncConfig != null) {
            if (StrUtil.isNotBlank(rightHandAiModelFuncConfig.getFuncName())) {
                wrapper.like(RightHandAiModelFuncConfig::getFuncName, rightHandAiModelFuncConfig.getFuncName());
            }
            if (StrUtil.isNotBlank(rightHandAiModelFuncConfig.getFuncCode())) {
                wrapper.like(RightHandAiModelFuncConfig::getFuncCode, rightHandAiModelFuncConfig.getFuncCode());
            }
            if (StrUtil.isNotBlank(rightHandAiModelFuncConfig.getModelType())) {
                wrapper.eq(RightHandAiModelFuncConfig::getModelType, rightHandAiModelFuncConfig.getModelType());
            }
            if (StrUtil.isNotBlank(rightHandAiModelFuncConfig.getGenerateMode())) {
                wrapper.eq(RightHandAiModelFuncConfig::getGenerateMode, rightHandAiModelFuncConfig.getGenerateMode());
            }
            if (StrUtil.isNotBlank(rightHandAiModelFuncConfig.getStatus())) {
                wrapper.eq(RightHandAiModelFuncConfig::getStatus, rightHandAiModelFuncConfig.getStatus());
            }
        }
        wrapper.orderByDesc(RightHandAiModelFuncConfig::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandAiModelFuncConfig(RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        if (StrUtil.isBlank(rightHandAiModelFuncConfig.getStatus())) {
            rightHandAiModelFuncConfig.setStatus("0");
        }
        rightHandAiModelFuncConfig.setDelFlag(DEL_FLAG_NORMAL);
        rightHandAiModelFuncConfig.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandAiModelFuncConfig) ? 1 : 0;
    }

    @Override
    public int updateRightHandAiModelFuncConfig(RightHandAiModelFuncConfig rightHandAiModelFuncConfig) {
        rightHandAiModelFuncConfig.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandAiModelFuncConfig) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiModelFuncConfigByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.update(Wrappers.<RightHandAiModelFuncConfig>lambdaUpdate()
                        .in(RightHandAiModelFuncConfig::getId, List.of(ids))
                        .eq(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_NORMAL)
                        .set(RightHandAiModelFuncConfig::getStatus, STATUS_DISABLED)
                        .set(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_DELETED)
                        .set(RightHandAiModelFuncConfig::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }

    @Override
    public int deleteRightHandAiModelFuncConfigById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.update(Wrappers.<RightHandAiModelFuncConfig>lambdaUpdate()
                        .eq(RightHandAiModelFuncConfig::getId, id)
                        .eq(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_NORMAL)
                        .set(RightHandAiModelFuncConfig::getStatus, STATUS_DISABLED)
                        .set(RightHandAiModelFuncConfig::getDelFlag, DEL_FLAG_DELETED)
                        .set(RightHandAiModelFuncConfig::getUpdateTime, DateUtils.getNowDate()))
                ? 1
                : 0;
    }
}
