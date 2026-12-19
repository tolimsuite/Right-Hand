package cn.tolim.righthand.application.core.platform.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceTag;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAiVoiceTagMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceTagService;
import cn.tolim.righthand.communal.utils.DateUtils;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.spring.service.impl.ServiceImpl;
import java.util.Arrays;
import java.util.List;
import org.springframework.stereotype.Service;

@Service
public class RightHandAiVoiceTagServiceImpl extends ServiceImpl<RightHandAiVoiceTagMapper, RightHandAiVoiceTag>
        implements IRightHandAiVoiceTagService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    @Override
    public RightHandAiVoiceTag selectRightHandAiVoiceTagById(Long id) {
        return this.getById(id);
    }

    @Override
    public List<RightHandAiVoiceTag> selectRightHandAiVoiceTagList(RightHandAiVoiceTag query) {
        LambdaQueryWrapper<RightHandAiVoiceTag> wrapper = Wrappers.lambdaQuery();
        if (query != null) {
            if (StrUtil.isNotBlank(query.getTagType())) {
                wrapper.eq(RightHandAiVoiceTag::getTagType, query.getTagType());
            }
            if (StrUtil.isNotBlank(query.getTagCode())) {
                wrapper.like(RightHandAiVoiceTag::getTagCode, query.getTagCode());
            }
            if (StrUtil.isNotBlank(query.getTagName())) {
                wrapper.like(RightHandAiVoiceTag::getTagName, query.getTagName());
            }
            if (StrUtil.isNotBlank(query.getStatus())) {
                wrapper.eq(RightHandAiVoiceTag::getStatus, query.getStatus());
            }
            if (StrUtil.isNotBlank(query.getDelFlag())) {
                wrapper.eq(RightHandAiVoiceTag::getDelFlag, query.getDelFlag());
            }
        }
        wrapper.orderByDesc(RightHandAiVoiceTag::getSortOrder).orderByDesc(RightHandAiVoiceTag::getId);
        return this.list(wrapper);
    }

    @Override
    public int insertRightHandAiVoiceTag(RightHandAiVoiceTag voiceTag) {
        voiceTag.setCreateTime(DateUtils.getNowDate());
        return this.save(voiceTag) ? 1 : 0;
    }

    @Override
    public int updateRightHandAiVoiceTag(RightHandAiVoiceTag voiceTag) {
        voiceTag.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(voiceTag) ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiVoiceTagByIds(Long[] ids) {
        if (ids == null || ids.length == 0) {
            return 0;
        }
        boolean ok = this.update(Wrappers.<RightHandAiVoiceTag>lambdaUpdate()
                .in(RightHandAiVoiceTag::getId, Arrays.asList(ids))
                .eq(RightHandAiVoiceTag::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandAiVoiceTag::getDelFlag, DEL_FLAG_DELETED)
                .set(RightHandAiVoiceTag::getUpdateTime, DateUtils.getNowDate()));
        return ok ? 1 : 0;
    }

    @Override
    public int deleteRightHandAiVoiceTagById(Long id) {
        if (id == null) {
            return 0;
        }
        RightHandAiVoiceTag update = new RightHandAiVoiceTag();
        update.setId(id);
        update.setDelFlag(DEL_FLAG_DELETED);
        update.setUpdateTime(DateUtils.getNowDate());
        return this.updateById(update) ? 1 : 0;
    }
}
