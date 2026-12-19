package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandExtractTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandExtractTaskServiceImpl extends ServiceImpl<RightHandExtractTaskMapper, RightHandExtractTask>
        implements IRightHandExtractTaskService {
    @Autowired
    private RightHandExtractTaskMapper rightHandExtractTaskMapper;

    @Override
    public RightHandExtractTask selectRightHandExtractTaskById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandExtractTask> selectRightHandExtractTaskList(RightHandExtractTask rightHandExtractTask) {
        LambdaQueryWrapper<RightHandExtractTask> wrapper = Wrappers.lambdaQuery();
        if (rightHandExtractTask != null) {
            if (rightHandExtractTask.getProjectId() != null) {
                wrapper.eq(RightHandExtractTask::getProjectId, rightHandExtractTask.getProjectId());
            }
            if (rightHandExtractTask.getEpisodeId() != null) {
                wrapper.eq(RightHandExtractTask::getEpisodeId, rightHandExtractTask.getEpisodeId());
            }
            if (rightHandExtractTask.getUserId() != null) {
                wrapper.eq(RightHandExtractTask::getUserId, rightHandExtractTask.getUserId());
            }
            if (StrUtil.isNotBlank(rightHandExtractTask.getTaskType())) {
                wrapper.eq(RightHandExtractTask::getTaskType, rightHandExtractTask.getTaskType());
            }
            if (StrUtil.isNotBlank(rightHandExtractTask.getStatus())) {
                wrapper.eq(RightHandExtractTask::getStatus, rightHandExtractTask.getStatus());
            }
            if (StrUtil.isNotBlank(rightHandExtractTask.getModelCode())) {
                wrapper.eq(RightHandExtractTask::getModelCode, rightHandExtractTask.getModelCode());
            }
            if (StrUtil.isNotBlank(rightHandExtractTask.getBillingStatus())) {
                wrapper.eq(RightHandExtractTask::getBillingStatus, rightHandExtractTask.getBillingStatus());
            }
        }
        wrapper.orderByDesc(RightHandExtractTask::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandExtractTask(RightHandExtractTask rightHandExtractTask) {
        rightHandExtractTask.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandExtractTask) ? 1 : 0;
    }

    @Override
    public int updateRightHandExtractTask(RightHandExtractTask rightHandExtractTask) {
        rightHandExtractTask.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandExtractTask) ? 1 : 0;
    }

    @Override
    public int deleteRightHandExtractTaskByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandExtractTaskById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
