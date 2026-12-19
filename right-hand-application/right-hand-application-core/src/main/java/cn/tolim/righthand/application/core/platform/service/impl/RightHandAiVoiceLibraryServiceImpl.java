package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiVoiceLibraryMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RightHandAiVoiceLibraryServiceImpl
        extends ServiceImpl<RightHandAiVoiceLibraryMapper, RightHandAiVoiceLibrary>
        implements IRightHandAiVoiceLibraryService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    @Override
    public RightHandAiVoiceLibrary selectRightHandAiVoiceLibraryById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandAiVoiceLibrary> selectRightHandAiVoiceLibraryList(RightHandAiVoiceLibrary query) {
        LambdaQueryWrapper<RightHandAiVoiceLibrary> wrapper = Wrappers.lambdaQuery();
        if (query != null) {
            if (query.getProviderId() != null) {
                wrapper.eq(RightHandAiVoiceLibrary::getProviderId, query.getProviderId());
            }
            if (query.getModelId() != null) {
                wrapper.eq(RightHandAiVoiceLibrary::getModelId, query.getModelId());
            }
            if (StrUtil.isNotBlank(query.getLanguage())) {
                wrapper.eq(RightHandAiVoiceLibrary::getLanguage, query.getLanguage());
            }
            if (StrUtil.isNotBlank(query.getGender())) {
                wrapper.eq(RightHandAiVoiceLibrary::getGender, query.getGender());
            }
            if (StrUtil.isNotBlank(query.getAgeRange())) {
                wrapper.eq(RightHandAiVoiceLibrary::getAgeRange, query.getAgeRange());
            }
            if (StrUtil.isNotBlank(query.getStatus())) {
                wrapper.eq(RightHandAiVoiceLibrary::getStatus, query.getStatus());
            }
            if (StrUtil.isNotBlank(query.getDelFlag())) {
                wrapper.eq(RightHandAiVoiceLibrary::getDelFlag, query.getDelFlag());
            }
            if (StrUtil.isNotBlank(query.getVoiceName())) {
                wrapper.like(RightHandAiVoiceLibrary::getVoiceName, query.getVoiceName());
            }
            if (StrUtil.isNotBlank(query.getVoiceCode())) {
                wrapper.like(RightHandAiVoiceLibrary::getVoiceCode, query.getVoiceCode());
            }
        }
        wrapper.orderByDesc(RightHandAiVoiceLibrary::getSortOrder).orderByDesc(RightHandAiVoiceLibrary::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandAiVoiceLibrary(RightHandAiVoiceLibrary voiceLibrary) {
        voiceLibrary.setCreateTime(DateUtils.getNowDate());
        return this.save(voiceLibrary) ? 1 : 0;
    }

    @Override
    public int updateRightHandAiVoiceLibrary(RightHandAiVoiceLibrary voiceLibrary) {
        voiceLibrary.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(voiceLibrary) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiVoiceLibraryByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        boolean ok = this.update(Wrappers.<RightHandAiVoiceLibrary>lambdaUpdate()
                .in(RightHandAiVoiceLibrary::getId, Arrays.asList(ids))
                .eq(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_DELETED)
                .set(RightHandAiVoiceLibrary::getUpdateTime, DateUtils.getNowDate()));
        return ok ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiVoiceLibraryById(Long id) {
        if (id == null) {
            return 0;
        }
        RightHandAiVoiceLibrary update = new RightHandAiVoiceLibrary();
        update.setId(id);
        update.setDelFlag(DEL_FLAG_DELETED);
        update.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(update) ? 1 : 0;
    }
}
