package cn.tolim.righthand.application.core.asset.audio.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetDeleteRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetListRequest;
import cn.tolim.righthand.application.core.asset.audio.dto.AudioAssetRenameRequest;
import cn.tolim.righthand.application.core.asset.audio.service.IAudioAssetBusinessService;
import cn.tolim.righthand.application.core.asset.audio.vo.AudioAssetVO;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioAssetService;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Objects;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class AudioAssetBusinessServiceImpl implements IAudioAssetBusinessService {

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    private static final int DEFAULT_PAGE_NUM = 1;

    private static final int DEFAULT_PAGE_SIZE = 10;

    private static final int MAX_PAGE_SIZE = 100;

    private static final int ASSET_TITLE_MAX_LEN = 200;

    @Resource
    private IRightHandAudioAssetService rightHandAudioAssetService;

    @Override
    public IPage<AudioAssetVO> listForClient(AudioAssetListRequest request, Long userId) {
        if (Objects.isNull(userId) || userId <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        return listInternal(request, userId, true);
    }

    @Override
    public IPage<AudioAssetVO> listForAdmin(AudioAssetListRequest request) {
        return listInternal(request, null, false);
    }

    @Override
    public AudioAssetVO getDetailForClient(Long id, Long userId) {
        if (Objects.isNull(id) || id <= 0 || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2", id, userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAudioAsset entity = rightHandAudioAssetService.selectRightHandAudioAssetById(id);
        if (Objects.isNull(entity) || Objects.equals(DEL_FLAG_DELETED, entity.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(userId, entity.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.4",
                    id,
                    entity.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        return toVO(entity, true);
    }

    @Override
    public AudioAssetVO getDetailForAdmin(Long id) {
        if (Objects.isNull(id) || id <= 0) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.5", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAudioAsset entity = rightHandAudioAssetService.selectRightHandAudioAssetById(id);
        if (Objects.isNull(entity)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        return toVO(entity, false);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void renameForClient(AudioAssetRenameRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId()) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.7", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        String title = StrUtil.trim(request.getAssetTitle());
        if (StrUtil.isBlank(title)) {
            log.info(Messages.get("log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.8"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.4"));
        }
        if (title.length() > ASSET_TITLE_MAX_LEN) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.9",
                    title.length()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.5"));
        }
        RightHandAudioAsset entity = rightHandAudioAssetService.selectRightHandAudioAssetById(request.getId());
        if (Objects.isNull(entity) || Objects.equals(DEL_FLAG_DELETED, entity.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.10",
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(userId, entity.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.11",
                    request.getId(),
                    entity.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }

        RightHandAudioAsset update = new RightHandAudioAsset();
        update.setId(entity.getId());
        update.setAssetTitle(title);
        update.setUpdateBy(String.valueOf(userId));
        update.setUpdateTime(new Date());
        int rows = rightHandAudioAssetService.updateRightHandAudioAsset(update);
        if (rows <= 0) {
            log.error(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.12",
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteForClient(AudioAssetDeleteRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(request.getId()) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.13", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAudioAsset entity = rightHandAudioAssetService.selectRightHandAudioAssetById(request.getId());
        if (Objects.isNull(entity) || Objects.equals(DEL_FLAG_DELETED, entity.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.14",
                    request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(userId, entity.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.15",
                    request.getId(),
                    entity.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        RightHandAudioAsset update = new RightHandAudioAsset();
        update.setId(entity.getId());
        update.setDelFlag(DEL_FLAG_DELETED);
        update.setUpdateBy(String.valueOf(userId));
        update.setUpdateTime(new Date());
        rightHandAudioAssetService.updateRightHandAudioAsset(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteForAdmin(Long[] ids) {
        if (ids == null || ids.length == 0) {
            log.info(
                    Messages.get("log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.16"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        for (Long id : ids) {
            if (Objects.isNull(id) || id <= 0) {
                log.info(Messages.get(
                        "log.application_core.asset.audio.service.impl.audio_asset_business_service_impl.17", id));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
            }
        }
        String operator = SecurityUtils.getUsername();
        Date now = new Date();
        for (Long id : ids) {
            RightHandAudioAsset update = new RightHandAudioAsset();
            update.setId(id);
            update.setDelFlag(DEL_FLAG_DELETED);
            update.setUpdateBy(operator);
            update.setUpdateTime(now);
            rightHandAudioAssetService.updateRightHandAudioAsset(update);
        }
    }

    private IPage<AudioAssetVO> listInternal(AudioAssetListRequest request, Long userId, boolean clientMode) {
        AudioAssetListRequest req = Objects.isNull(request) ? new AudioAssetListRequest() : request;
        int pageNum = Objects.isNull(req.getPageNum()) || req.getPageNum() < 1 ? DEFAULT_PAGE_NUM : req.getPageNum();
        int pageSize = normalizePageSize(req.getPageSize());

        LambdaQueryWrapper<RightHandAudioAsset> wrapper = buildQueryWrapper(req, userId, clientMode, true);

        Page<RightHandAudioAsset> page = new Page<>(pageNum, pageSize);
        IPage<RightHandAudioAsset> result = rightHandAudioAssetService.page(page, wrapper);

        List<AudioAssetVO> voList = new ArrayList<>(result.getRecords().size());
        for (RightHandAudioAsset entity : result.getRecords()) {
            voList.add(toVO(entity, clientMode));
        }
        Page<AudioAssetVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    @Override
    public List<RightHandAudioAsset> listEntitiesForExport(AudioAssetListRequest request) {
        AudioAssetListRequest req = Objects.isNull(request) ? new AudioAssetListRequest() : request;
        LambdaQueryWrapper<RightHandAudioAsset> wrapper = buildQueryWrapper(req, null, false, false);
        return rightHandAudioAssetService.list(wrapper);
    }

    private LambdaQueryWrapper<RightHandAudioAsset> buildQueryWrapper(
            AudioAssetListRequest req, Long userId, boolean clientMode, boolean withSelect) {
        LambdaQueryWrapper<RightHandAudioAsset> wrapper = Wrappers.lambdaQuery();
        if (withSelect) {
            wrapper.select(
                    RightHandAudioAsset::getId,
                    RightHandAudioAsset::getUserId,
                    RightHandAudioAsset::getProjectId,
                    RightHandAudioAsset::getEpisodeId,
                    RightHandAudioAsset::getStoryboardId,
                    RightHandAudioAsset::getAudioRecordId,
                    RightHandAudioAsset::getMediaTaskId,
                    RightHandAudioAsset::getAudioUrl,
                    RightHandAudioAsset::getDurationMs,
                    RightHandAudioAsset::getAvatarUrl,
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
                    RightHandAudioAsset::getCreateTime,
                    RightHandAudioAsset::getUpdateTime);
        }
        if (clientMode && Objects.nonNull(userId)) {
            wrapper.eq(RightHandAudioAsset::getUserId, userId);
        }
        if (clientMode) {
            wrapper.eq(RightHandAudioAsset::getDelFlag, DEL_FLAG_NORMAL);
        } else if (StrUtil.isNotBlank(req.getDelFlag())) {
            wrapper.eq(RightHandAudioAsset::getDelFlag, req.getDelFlag());
        }
        if (Objects.nonNull(req.getProjectId())) {
            wrapper.eq(RightHandAudioAsset::getProjectId, req.getProjectId());
        }
        if (Objects.nonNull(req.getEpisodeId())) {
            wrapper.eq(RightHandAudioAsset::getEpisodeId, req.getEpisodeId());
        }
        if (Objects.nonNull(req.getStoryboardId())) {
            wrapper.eq(RightHandAudioAsset::getStoryboardId, req.getStoryboardId());
        }
        if (Objects.nonNull(req.getVoiceLibraryId())) {
            wrapper.eq(RightHandAudioAsset::getVoiceLibraryId, req.getVoiceLibraryId());
        }
        if (StrUtil.isNotBlank(req.getVoiceName())) {
            wrapper.like(RightHandAudioAsset::getVoiceName, req.getVoiceName());
        }
        if (StrUtil.isNotBlank(req.getAssetTitle())) {
            wrapper.like(RightHandAudioAsset::getAssetTitle, req.getAssetTitle());
        }
        if (StrUtil.isNotBlank(req.getEmotion())) {
            wrapper.eq(RightHandAudioAsset::getEmotion, req.getEmotion());
        }
        if (Objects.nonNull(req.getAudioSource())) {
            wrapper.eq(RightHandAudioAsset::getAudioSource, req.getAudioSource());
        }
        if (Boolean.TRUE.equals(req.getPersonalVoiceOnly())) {
            PersonalVoiceAssetService.filterPersonalVoices(wrapper);
        }
        wrapper.orderByDesc(RightHandAudioAsset::getId);
        return wrapper;
    }

    private AudioAssetVO toVO(RightHandAudioAsset entity, boolean clientMode) {
        AudioAssetVO vo = new AudioAssetVO();
        vo.setId(entity.getId());
        vo.setUserId(entity.getUserId());
        vo.setProjectId(entity.getProjectId());
        vo.setEpisodeId(entity.getEpisodeId());
        vo.setStoryboardId(entity.getStoryboardId());
        vo.setAudioRecordId(entity.getAudioRecordId());
        vo.setMediaTaskId(entity.getMediaTaskId());
        vo.setAudioUrl(entity.getAudioUrl());
        vo.setDurationMs(entity.getDurationMs());
        vo.setAvatarUrl(entity.getAvatarUrl());
        vo.setFileSize(entity.getFileSize());
        vo.setAudioFormat(entity.getAudioFormat());
        vo.setSampleRate(entity.getSampleRate());
        vo.setTtsText(entity.getTtsText());
        vo.setVoiceLibraryId(entity.getVoiceLibraryId());
        vo.setVoiceModelId(entity.getVoiceModelId());
        vo.setVoiceCode(entity.getVoiceCode());
        vo.setVoiceName(entity.getVoiceName());
        vo.setEmotion(entity.getEmotion());
        vo.setSpeechRate(entity.getSpeechRate());
        vo.setLoudnessRate(entity.getLoudnessRate());
        vo.setPitch(entity.getPitch());
        vo.setAudioSource(entity.getAudioSource());
        vo.setAssetTitle(entity.getAssetTitle());
        vo.setCreateTime(entity.getCreateTime());
        if (!clientMode) {
            vo.setRemark(entity.getRemark());
            vo.setDelFlag(entity.getDelFlag());
            vo.setUpdateTime(entity.getUpdateTime());
        }
        return vo;
    }

    private int normalizePageSize(Integer pageSize) {
        if (Objects.isNull(pageSize) || pageSize <= 0) {
            return DEFAULT_PAGE_SIZE;
        }
        return Math.min(pageSize, MAX_PAGE_SIZE);
    }
}
