package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandBalanceLog;
import cn.tolim.righthand.application.core.platform.domain.dto.BalanceConsumeAggDTO;
import cn.tolim.righthand.application.core.platform.mapper.RightHandBalanceLogMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandBalanceLogService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandBalanceLogServiceImpl extends ServiceImpl<RightHandBalanceLogMapper, RightHandBalanceLog>
        implements IRightHandBalanceLogService {
    @Autowired
    private RightHandBalanceLogMapper rightHandBalanceLogMapper;

    @Override
    public RightHandBalanceLog selectRightHandBalanceLogById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandBalanceLog> selectRightHandBalanceLogList(RightHandBalanceLog rightHandBalanceLog) {
        LambdaQueryWrapper<RightHandBalanceLog> wrapper = Wrappers.lambdaQuery();
        if (rightHandBalanceLog != null) {
            if (rightHandBalanceLog.getUserId() != null) {
                wrapper.eq(RightHandBalanceLog::getUserId, rightHandBalanceLog.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandBalanceLog.getChangeType())) {
                wrapper.eq(RightHandBalanceLog::getChangeType, rightHandBalanceLog.getChangeType());
            }
            if (StrUtil.isNotBlank(rightHandBalanceLog.getRelatedId())) {
                wrapper.eq(RightHandBalanceLog::getRelatedId, rightHandBalanceLog.getRelatedId());
            }
            if (StrUtil.isNotBlank(rightHandBalanceLog.getBizType())) {
                wrapper.eq(RightHandBalanceLog::getBizType, rightHandBalanceLog.getBizType());
            }
            if (StrUtil.isNotBlank(rightHandBalanceLog.getBizName())) {
                wrapper.like(RightHandBalanceLog::getBizName, rightHandBalanceLog.getBizName());
            }
        }
        wrapper.orderByDesc(RightHandBalanceLog::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandBalanceLog(RightHandBalanceLog rightHandBalanceLog) {
        rightHandBalanceLog.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandBalanceLog) ? 1 : 0;
    }

    @Override
    public int updateRightHandBalanceLog(RightHandBalanceLog rightHandBalanceLog) {
        rightHandBalanceLog.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandBalanceLog) ? 1 : 0;
    }

    @Override
    public int deleteRightHandBalanceLogByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandBalanceLogById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }

    @Override
    public List<BalanceConsumeAggDTO> selectUserConsumeAgg(Long userId) {
        return rightHandBalanceLogMapper.selectUserConsumeAgg(userId);
    }
}
