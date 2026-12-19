package cn.tolim.righthand.application.core.voice.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceTag;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceTagService;
import cn.tolim.righthand.application.core.voice.constant.VoiceLibraryConstants;
import cn.tolim.righthand.application.core.voice.dto.VoiceTagListRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceTagUpsertRequest;
import cn.tolim.righthand.application.core.voice.service.IVoiceTagBusinessService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class VoiceTagBusinessServiceImpl implements IVoiceTagBusinessService {
    private static final String STATUS_ENABLED = "0";

    private static final String STATUS_DISABLED = "1";

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    @Resource
    private IRightHandAiVoiceTagService rightHandAiVoiceTagService;

    @Override
    public List<RightHandAiVoiceTag> listVoiceTags(VoiceTagListRequest request) {
        if (Objects.isNull(request)) {
            request = new VoiceTagListRequest();
        }
        RightHandAiVoiceTag query = new RightHandAiVoiceTag();
        query.setTagType(request.getTagType());
        query.setTagCode(request.getTagCode());
        query.setTagName(request.getTagName());
        query.setStatus(request.getStatus());
        query.setDelFlag(request.getDelFlag());
        return rightHandAiVoiceTagService.selectRightHandAiVoiceTagList(query);
    }

    @Override
    public RightHandAiVoiceTag getVoiceTagDetail(Long id) {
        if (Objects.isNull(id)) {
            log.info("getVoiceTagDetail id 为空");
            throw new ServiceException("参数错误");
        }
        RightHandAiVoiceTag tag = rightHandAiVoiceTagService.selectRightHandAiVoiceTagById(id);
        if (Objects.isNull(tag)) {
            log.info("getVoiceTagDetail 未命中, id={}", id);
            throw new ServiceException("数据不存在");
        }
        return tag;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createVoiceTag(VoiceTagUpsertRequest request) {
        validateUpsert(request, false);

        ensureTagCodeNotConflict(request.getTagType(), request.getTagCode(), null);

        RightHandAiVoiceTag tag = new RightHandAiVoiceTag();
        tag.setTagType(request.getTagType());
        tag.setTagCode(request.getTagCode());
        tag.setTagName(request.getTagName());
        tag.setSortOrder(Objects.isNull(request.getSortOrder()) ? 0 : request.getSortOrder());
        tag.setStatus(StrUtil.isBlank(request.getStatus()) ? STATUS_ENABLED : request.getStatus());
        tag.setDelFlag(DEL_FLAG_NORMAL);
        tag.setRemark(request.getRemark());
        tag.setCreateBy(SecurityUtils.getUsername());
        tag.setCreateTime(new Date());
        tag.setUpdateBy(SecurityUtils.getUsername());
        tag.setUpdateTime(new Date());

        int rows = rightHandAiVoiceTagService.insertRightHandAiVoiceTag(tag);
        if (rows <= 0) {
            log.warn("createVoiceTag 数据库保存失败");
            throw new ServiceException("保存失败，请重试");
        }
        return tag.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVoiceTag(VoiceTagUpsertRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.info("updateVoiceTag 缺少 id");
            throw new ServiceException("参数错误");
        }
        validateUpsert(request, true);

        RightHandAiVoiceTag existing = rightHandAiVoiceTagService.selectRightHandAiVoiceTagById(request.getId());
        if (Objects.isNull(existing) || Objects.equals("2", existing.getDelFlag())) {
            log.info("updateVoiceTag 未命中, id={}", request.getId());
            throw new ServiceException("数据不存在");
        }
        ensureTagCodeNotConflict(request.getTagType(), request.getTagCode(), request.getId());

        RightHandAiVoiceTag tag = new RightHandAiVoiceTag();
        tag.setId(request.getId());
        tag.setTagType(request.getTagType());
        tag.setTagCode(request.getTagCode());
        tag.setTagName(request.getTagName());
        tag.setSortOrder(request.getSortOrder());
        if (StrUtil.isNotBlank(request.getStatus())) {
            tag.setStatus(request.getStatus());
        }
        tag.setRemark(request.getRemark());
        tag.setUpdateBy(SecurityUtils.getUsername());
        tag.setUpdateTime(new Date());

        int rows = rightHandAiVoiceTagService.updateRightHandAiVoiceTag(tag);
        if (rows <= 0) {
            log.warn("updateVoiceTag 数据库保存失败, id={}", request.getId());
            throw new ServiceException("保存失败，请重试");
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteVoiceTags(Long[] ids) {
        if (ids == null || ids.length == 0) {
            log.info("deleteVoiceTags ids 为空");
            throw new ServiceException("参数错误");
        }
        if (ids.length > VoiceLibraryConstants.DELETE_BATCH_MAX) {
            log.info("deleteVoiceTags 超过批量上限, count={}", ids.length);
            throw new ServiceException("数量超出限制");
        }
        for (Long id : ids) {
            if (Objects.isNull(id) || id <= 0) {
                log.info("deleteVoiceTags 非法 id={}", id);
                throw new ServiceException("参数错误");
            }
        }
        for (Long id : ids) {
            RightHandAiVoiceTag entity = new RightHandAiVoiceTag();
            entity.setId(id);
            entity.setDelFlag(DEL_FLAG_DELETED);
            entity.setUpdateBy(SecurityUtils.getUsername());
            entity.setUpdateTime(new Date());
            rightHandAiVoiceTagService.updateById(entity);
        }
    }

    @Override
    public List<RightHandAiVoiceTag> listActiveTagsByType(String tagType) {
        if (StrUtil.isBlank(tagType) || !VoiceLibraryConstants.TAG_TYPES.contains(tagType)) {
            return new ArrayList<>();
        }
        LambdaQueryWrapper<RightHandAiVoiceTag> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAiVoiceTag::getId,
                RightHandAiVoiceTag::getTagType,
                RightHandAiVoiceTag::getTagCode,
                RightHandAiVoiceTag::getTagName,
                RightHandAiVoiceTag::getSortOrder,
                RightHandAiVoiceTag::getStatus,
                RightHandAiVoiceTag::getDelFlag);
        wrapper.eq(RightHandAiVoiceTag::getTagType, tagType);
        wrapper.eq(RightHandAiVoiceTag::getStatus, STATUS_ENABLED);
        wrapper.eq(RightHandAiVoiceTag::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.orderByDesc(RightHandAiVoiceTag::getSortOrder).orderByDesc(RightHandAiVoiceTag::getId);
        return rightHandAiVoiceTagService.list(wrapper);
    }

    @Override
    public List<String> findMissingTagCodes(String tagType, List<String> tagCodes) {
        if (CollectionUtil.isEmpty(tagCodes)) {
            return new ArrayList<>();
        }
        List<RightHandAiVoiceTag> actives = listActiveTagsByType(tagType);
        Set<String> activeCodes = new HashSet<>();
        for (RightHandAiVoiceTag tag : actives) {
            activeCodes.add(tag.getTagCode());
        }
        List<String> missing = new ArrayList<>();
        for (String code : tagCodes) {
            if (!activeCodes.contains(code)) {
                missing.add(code);
            }
        }
        return missing;
    }

    private void validateUpsert(VoiceTagUpsertRequest request, boolean isUpdate) {
        if (Objects.isNull(request)) {
            log.info("validateUpsert request 为空");
            throw new ServiceException("参数错误");
        }
        if (StrUtil.isBlank(request.getTagType())) {
            log.info("validateUpsert tagType 为空");
            throw new ServiceException("类型不支持");
        }
        if (!VoiceLibraryConstants.TAG_TYPES.contains(request.getTagType())) {
            log.info("validateUpsert tagType 非法, tagType={}", request.getTagType());
            throw new ServiceException("类型不支持");
        }
        if (StrUtil.isBlank(request.getTagCode())) {
            log.info("validateUpsert tagCode 为空");
            throw new ServiceException("编码格式有误");
        }
        if (StrUtil.isBlank(request.getTagName())) {
            log.info("validateUpsert tagName 为空");
            throw new ServiceException("名称格式有误");
        }
    }

    private void ensureTagCodeNotConflict(String tagType, String tagCode, Long selfId) {
        LambdaQueryWrapper<RightHandAiVoiceTag> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAiVoiceTag::getId,
                RightHandAiVoiceTag::getTagType,
                RightHandAiVoiceTag::getTagCode,
                RightHandAiVoiceTag::getDelFlag);
        wrapper.eq(RightHandAiVoiceTag::getTagType, tagType);
        wrapper.eq(RightHandAiVoiceTag::getTagCode, tagCode);
        wrapper.eq(RightHandAiVoiceTag::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.last("LIMIT 1");
        RightHandAiVoiceTag conflict = rightHandAiVoiceTagService.getOne(wrapper, false);
        if (Objects.nonNull(conflict) && !Objects.equals(conflict.getId(), selfId)) {
            log.info(
                    "ensureTagCodeNotConflict 冲突, tagType={}, tagCode={}, conflictId={}",
                    tagType,
                    tagCode,
                    conflict.getId());
            throw new ServiceException("编码已存在");
        }
    }
}
