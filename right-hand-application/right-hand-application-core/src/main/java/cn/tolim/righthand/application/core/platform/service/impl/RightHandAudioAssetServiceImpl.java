package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioAssetMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioAssetService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Service;

@Service
public class RightHandAudioAssetServiceImpl extends ServiceImpl<RightHandAudioAssetMapper, RightHandAudioAsset>
        implements IRightHandAudioAssetService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    @Override
    public RightHandAudioAsset selectRightHandAudioAssetById(Long id) {
        if (Objects.isNull(id) || id <= 0) {
            return null;
        }
        return this.getById(id);
    }

    @Override
    public List<RightHandAudioAsset> selectRightHandAudioAssetList(RightHandAudioAsset rightHandAudioAsset) {
        LambdaQueryWrapper<RightHandAudioAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAudioAsset::getId,
                RightHandAudioAsset::getUserId,
                RightHandAudioAsset::getProjectId,
                RightHandAudioAsset::getEpisodeId,
                RightHandAudioAsset::getStoryboardId,
                RightHandAudioAsset::getAudioRecordId,
                RightHandAudioAsset::getMediaTaskId,
                RightHandAudioAsset::getAudioUrl,
                RightHandAudioAsset::getFileSize,
                RightHandAudioAsset::getAudioFormat,
                RightHandAudioAsset::getSampleRate,
                RightHandAudioAsset::getTtsText,
                RightHandAudioAsset::getVoiceLibraryId,
                RightHandAudioAsset::getVoiceModelId,
                RightHandAudioAsset::getVoiceCode,
                RightHandAudioAsset::getVoiceName,
                RightHandAudioAsset::getEmotion,
                RightHandAudioAsset::getSpeechRate,
                RightHandAudioAsset::getLoudnessRate,
                RightHandAudioAsset::getPitch,
                RightHandAudioAsset::getAudioSource,
                RightHandAudioAsset::getAssetTitle,
                RightHandAudioAsset::getRemark,
                RightHandAudioAsset::getDelFlag,
                RightHandAudioAsset::getCreateBy,
                RightHandAudioAsset::getCreateTime,
                RightHandAudioAsset::getUpdateBy,
                RightHandAudioAsset::getUpdateTime);
        if (Objects.nonNull(rightHandAudioAsset)) {
            if (Objects.nonNull(rightHandAudioAsset.getUserId())) {
                wrapper.eq(RightHandAudioAsset::getUserId, rightHandAudioAsset.getUserId());
            }
            if (Objects.nonNull(rightHandAudioAsset.getProjectId())) {
                wrapper.eq(RightHandAudioAsset::getProjectId, rightHandAudioAsset.getProjectId());
            }
            if (Objects.nonNull(rightHandAudioAsset.getEpisodeId())) {
                wrapper.eq(RightHandAudioAsset::getEpisodeId, rightHandAudioAsset.getEpisodeId());
            }
            if (Objects.nonNull(rightHandAudioAsset.getStoryboardId())) {
                wrapper.eq(RightHandAudioAsset::getStoryboardId, rightHandAudioAsset.getStoryboardId());
            }
            if (Objects.nonNull(rightHandAudioAsset.getVoiceLibraryId())) {
                wrapper.eq(RightHandAudioAsset::getVoiceLibraryId, rightHandAudioAsset.getVoiceLibraryId());
            }
            if (StrUtil.isNotBlank(rightHandAudioAsset.getVoiceCode())) {
                wrapper.eq(RightHandAudioAsset::getVoiceCode, rightHandAudioAsset.getVoiceCode());
            }
            if (Objects.nonNull(rightHandAudioAsset.getAudioSource())) {
                wrapper.eq(RightHandAudioAsset::getAudioSource, rightHandAudioAsset.getAudioSource());
            }
            if (StrUtil.isNotBlank(rightHandAudioAsset.getDelFlag())) {
                wrapper.eq(RightHandAudioAsset::getDelFlag, rightHandAudioAsset.getDelFlag());
            }
            if (StrUtil.isNotBlank(rightHandAudioAsset.getAssetTitle())) {
                wrapper.like(RightHandAudioAsset::getAssetTitle, rightHandAudioAsset.getAssetTitle());
            }
        }
        wrapper.orderByDesc(RightHandAudioAsset::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandAudioAsset(RightHandAudioAsset rightHandAudioAsset) {
        if (Objects.isNull(rightHandAudioAsset)) {
            return 0;
        }
        if (Objects.isNull(rightHandAudioAsset.getCreateTime())) {
            rightHandAudioAsset.setCreateTime(DateUtils.getNowDate());
        }
        if (StrUtil.isBlank(rightHandAudioAsset.getDelFlag())) {
            rightHandAudioAsset.setDelFlag(DEL_FLAG_NORMAL);
        }
        return this.save(rightHandAudioAsset) ? 1 : 0;
    }

    @Override
    public int updateRightHandAudioAsset(RightHandAudioAsset rightHandAudioAsset) {
        if (Objects.isNull(rightHandAudioAsset) || Objects.isNull(rightHandAudioAsset.getId())) {
            return 0;
        }
        rightHandAudioAsset.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(rightHandAudioAsset) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAudioAssetByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        boolean ok = this.update(Wrappers.<RightHandAudioAsset>lambdaUpdate()
                .in(RightHandAudioAsset::getId, Arrays.asList(ids))
                .eq(RightHandAudioAsset::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandAudioAsset::getDelFlag, DEL_FLAG_DELETED)
                .set(RightHandAudioAsset::getUpdateTime, DateUtils.getNowDate()));
        return ok ? 1 : 0;
    }

    @Override
    public int deleteRightHandAudioAssetById(Long id) {
        if (Objects.isNull(id) || id <= 0) {
            return 0;
        }
        RightHandAudioAsset update = new RightHandAudioAsset();
        update.setId(id);
        update.setDelFlag(DEL_FLAG_DELETED);
        update.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(update) ? 1 : 0;
    }

    @Override
    public RightHandAudioAsset selectByAudioRecordId(Long audioRecordId) {
        if (Objects.isNull(audioRecordId) || audioRecordId <= 0) {
            return null;
        }
        LambdaQueryWrapper<RightHandAudioAsset> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAudioAsset::getId,
                RightHandAudioAsset::getAudioRecordId,
                RightHandAudioAsset::getAudioUrl,
                RightHandAudioAsset::getDelFlag);
        wrapper.eq(RightHandAudioAsset::getAudioRecordId, audioRecordId);
        wrapper.last("LIMIT 1");
        return this.list(wrapper).stream().findFirst().orElse(null);
    }
}
