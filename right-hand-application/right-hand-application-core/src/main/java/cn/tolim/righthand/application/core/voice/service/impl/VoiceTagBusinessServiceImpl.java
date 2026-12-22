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
import cn.tolim.righthand.support.i18n.Messages;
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
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.1"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAiVoiceTag tag = rightHandAiVoiceTagService.selectRightHandAiVoiceTagById(id);
        if (Objects.isNull(tag)) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.2", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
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
            log.warn(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.3"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
        return tag.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVoiceTag(VoiceTagUpsertRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.4"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        validateUpsert(request, true);

        RightHandAiVoiceTag existing = rightHandAiVoiceTagService.selectRightHandAiVoiceTagById(request.getId());
        if (Objects.isNull(existing) || Objects.equals("2", existing.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_tag_business_service_impl.5", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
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
            log.warn(Messages.get(
                    "log.application_core.voice.service.impl.voice_tag_business_service_impl.6", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteVoiceTags(Long[] ids) {
        if (ids == null || ids.length == 0) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.7"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (ids.length > VoiceLibraryConstants.DELETE_BATCH_MAX) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_tag_business_service_impl.8", ids.length));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.1"));
        }
        for (Long id : ids) {
            if (Objects.isNull(id) || id <= 0) {
                log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.9", id));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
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
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.10"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (StrUtil.isBlank(request.getTagType())) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.11"));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (!VoiceLibraryConstants.TAG_TYPES.contains(request.getTagType())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_tag_business_service_impl.12",
                    request.getTagType()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }
        if (StrUtil.isBlank(request.getTagCode())) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.13"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.3"));
        }
        if (StrUtil.isBlank(request.getTagName())) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_tag_business_service_impl.14"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.2"));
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
        RightHandAiVoiceTag conflict =
                rightHandAiVoiceTagService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.nonNull(conflict) && !Objects.equals(conflict.getId(), selfId)) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_tag_business_service_impl.15",
                    tagType,
                    tagCode,
                    conflict.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.1"));
        }
    }
}
