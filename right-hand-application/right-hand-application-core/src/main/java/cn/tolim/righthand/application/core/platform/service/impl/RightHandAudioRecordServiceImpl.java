package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RightHandAudioRecordServiceImpl extends ServiceImpl<RightHandAudioRecordMapper, RightHandAudioRecord>
        implements IRightHandAudioRecordService {
    @Override
    public RightHandAudioRecord selectRightHandAudioRecordById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandAudioRecord> selectRightHandAudioRecordList(RightHandAudioRecord rightHandAudioRecord) {
        LambdaQueryWrapper<RightHandAudioRecord> wrapper = Wrappers.lambdaQuery();
        if (rightHandAudioRecord != null) {
            if (rightHandAudioRecord.getUserId() != null) {
                wrapper.eq(RightHandAudioRecord::getUserId, rightHandAudioRecord.getUserId());
            }
            if (rightHandAudioRecord.getProjectId() != null) {
                wrapper.eq(RightHandAudioRecord::getProjectId, rightHandAudioRecord.getProjectId());
            }
            if (rightHandAudioRecord.getEpisodeId() != null) {
                wrapper.eq(RightHandAudioRecord::getEpisodeId, rightHandAudioRecord.getEpisodeId());
            }
            if (rightHandAudioRecord.getStoryboardId() != null) {
                wrapper.eq(RightHandAudioRecord::getStoryboardId, rightHandAudioRecord.getStoryboardId());
            }
            if (rightHandAudioRecord.getAudioSource() != null) {
                wrapper.eq(RightHandAudioRecord::getAudioSource, rightHandAudioRecord.getAudioSource());
            }
            if (rightHandAudioRecord.getVoiceModelId() != null) {
                wrapper.eq(RightHandAudioRecord::getVoiceModelId, rightHandAudioRecord.getVoiceModelId());
            }
            if (rightHandAudioRecord.getVoiceLibraryId() != null) {
                wrapper.eq(RightHandAudioRecord::getVoiceLibraryId, rightHandAudioRecord.getVoiceLibraryId());
            }
            if (StrUtil.isNotBlank(rightHandAudioRecord.getTimbreCode())) {
                wrapper.eq(RightHandAudioRecord::getTimbreCode, rightHandAudioRecord.getTimbreCode());
            }
            if (rightHandAudioRecord.getEnableLipSync() != null) {
                wrapper.eq(RightHandAudioRecord::getEnableLipSync, rightHandAudioRecord.getEnableLipSync());
            }
            if (StrUtil.isNotBlank(rightHandAudioRecord.getStatus())) {
                wrapper.eq(RightHandAudioRecord::getStatus, rightHandAudioRecord.getStatus());
            }
        }
        wrapper.orderByDesc(RightHandAudioRecord::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandAudioRecord(RightHandAudioRecord rightHandAudioRecord) {
        rightHandAudioRecord.setCreateTime(DateUtils.getNowDate());
        return this.save(rightHandAudioRecord) ? 1 : 0;
    }

    @Override
    public int updateRightHandAudioRecord(RightHandAudioRecord rightHandAudioRecord) {
        rightHandAudioRecord.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandAudioRecord) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAudioRecordByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        return this.removeByIds(Arrays.asList(ids)) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAudioRecordById(Long id) {
        if (id == null) {
            return 0;
        }
        return this.removeById(id) ? 1 : 0;
    }
}
