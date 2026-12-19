package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
public class RightHandGenRecordServiceImpl extends ServiceImpl<RightHandGenRecordMapper, RightHandGenRecord>
        implements IRightHandGenRecordService {
    @Autowired
    private RightHandGenRecordMapper rightHandGenRecordMapper;

    @Override
    public RightHandGenRecord selectRightHandGenRecordById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandGenRecord> selectRightHandGenRecordList(RightHandGenRecord rightHandGenRecord) {
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        if (rightHandGenRecord != null) {
            if (rightHandGenRecord.getUserId() != null) {
                wrapper.eq(RightHandGenRecord::getUserId, rightHandGenRecord.getUserId());
            }
            if (rightHandGenRecord.getProjectId() != null) {
                wrapper.eq(RightHandGenRecord::getProjectId, rightHandGenRecord.getProjectId());
            }
            if (rightHandGenRecord.getEpisodeId() != null) {
                wrapper.eq(RightHandGenRecord::getEpisodeId, rightHandGenRecord.getEpisodeId());
            }
            if (rightHandGenRecord.getStoryboardId() != null) {
                wrapper.eq(RightHandGenRecord::getStoryboardId, rightHandGenRecord.getStoryboardId());
            }
            if (StrUtil.isNotBlank(rightHandGenRecord.getGenType())) {
                wrapper.eq(RightHandGenRecord::getGenType, rightHandGenRecord.getGenType());
            }
            if (StrUtil.isNotBlank(rightHandGenRecord.getTaskId())) {
                wrapper.eq(RightHandGenRecord::getTaskId, rightHandGenRecord.getTaskId());
            }
            if (rightHandGenRecord.getStatus() != null) {
                wrapper.eq(RightHandGenRecord::getStatus, rightHandGenRecord.getStatus());
            }
            if (rightHandGenRecord.getModelId() != null) {
                wrapper.eq(RightHandGenRecord::getModelId, rightHandGenRecord.getModelId());
            }
            if (rightHandGenRecord.getIsSelected() != null) {
                wrapper.eq(RightHandGenRecord::getIsSelected, rightHandGenRecord.getIsSelected());
            }
        }
        wrapper.orderByDesc(RightHandGenRecord::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandGenRecord(RightHandGenRecord rightHandGenRecord) {
        rightHandGenRecord.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandGenRecord) ? 1 : 0;
    }

    @Override
    public int updateRightHandGenRecord(RightHandGenRecord rightHandGenRecord) {
        rightHandGenRecord.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandGenRecord) ? 1 : 0;
    }

    @Override
    public int deleteRightHandGenRecordByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandGenRecordById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
