package cn.tolim.righthand.application.core.voice.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.json.JSONArray;
import cn.hutool.json.JSONUtil;
import cn.tolim.righthand.application.core.heart.HeartModelCapabilityHydrator;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceTag;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.voice.constant.VoiceLibraryConstants;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryListRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryStatusRequest;
import cn.tolim.righthand.application.core.voice.dto.VoiceLibraryUpsertRequest;
import cn.tolim.righthand.application.core.voice.service.IVoiceLibraryBusinessService;
import cn.tolim.righthand.application.core.voice.service.IVoiceTagBusinessService;
import cn.tolim.righthand.application.core.voice.util.VoiceEmotionCapability;
import cn.tolim.righthand.application.core.voice.vo.VoiceEnumItemVO;
import cn.tolim.righthand.application.core.voice.vo.VoiceLibraryVO;
import cn.tolim.righthand.application.core.voice.vo.VoiceTagBundleVO;
import cn.tolim.righthand.application.core.voice.vo.VoiceTagItemVO;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.metadata.IPage;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class VoiceLibraryBusinessServiceImpl implements IVoiceLibraryBusinessService {
    private static final String STATUS_ENABLED = "0";

    private static final String STATUS_DISABLED = "1";

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String MODEL_TYPE_AUDIO = "audio";

    private static final String DEL_FLAG_DELETED = "2";

    private static final int DEFAULT_PAGE_NUM = 1;

    private static final int DEFAULT_PAGE_SIZE = 10;

    private static final String URL_PREFIX_HTTP = "http://";
    private static final String URL_PREFIX_HTTPS = "https://";

    private static final String OFFLINE_TIME_NEVER_STR = "9999-12-31 00:00:00";
    private static final String OFFLINE_TIME_PATTERN = "yyyy-MM-dd HH:mm:ss";
    private static final Date OFFLINE_TIME_NEVER =
            cn.hutool.core.date.DateUtil.parse(OFFLINE_TIME_NEVER_STR, OFFLINE_TIME_PATTERN);

    @Resource
    private IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    @Resource
    private IRightHandAiModelService rightHandAiModelService;

    @Resource
    private IRightHandAiProviderService rightHandAiProviderService;

    @Resource
    private IVoiceTagBusinessService voiceTagBusinessService;

    @Resource
    private HeartModelCapabilityHydrator modelCapabilities;

    @Override
    public IPage<VoiceLibraryVO> listForAdmin(VoiceLibraryListRequest request) {
        return listInternal(request, false);
    }

    @Override
    public IPage<VoiceLibraryVO> listForClient(VoiceLibraryListRequest request) {
        return listInternal(request, true);
    }

    @Override
    public VoiceLibraryVO getDetail(Long id) {
        if (Objects.isNull(id) || id <= 0) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.1", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAiVoiceLibrary entity = rightHandAiVoiceLibraryService.selectRightHandAiVoiceLibraryById(id);
        if (Objects.isNull(entity)) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.2", id));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        VoiceLibraryVO vo = toVO(entity, false);
        enrichProviderModelName(java.util.Collections.singletonList(vo));
        return vo;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long createVoice(VoiceLibraryUpsertRequest request) {
        validateUpsertFields(request);

        RightHandAiModel model = selectModelForValidation(request.getModelId());
        ensureUniqueVoiceCode(request.getModelId(), request.getVoiceCode(), null);
        validateTagArrays(request, model);

        RightHandAiVoiceLibrary entity = new RightHandAiVoiceLibrary();
        applyUpsert(entity, request);
        entity.setProviderId(model.getProviderId());
        entity.setStatus(normalizeStatus(request.getStatus(), STATUS_ENABLED));
        entity.setDelFlag(DEL_FLAG_NORMAL);
        String operator = SecurityUtils.getUsername();
        entity.setCreateBy(operator);
        entity.setCreateTime(new Date());
        entity.setUpdateBy(operator);
        entity.setUpdateTime(new Date());

        int rows = rightHandAiVoiceLibraryService.insertRightHandAiVoiceLibrary(entity);
        if (rows <= 0) {
            log.warn(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.3"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
        return entity.getId();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVoice(VoiceLibraryUpsertRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.4"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAiVoiceLibrary existing =
                rightHandAiVoiceLibraryService.selectRightHandAiVoiceLibraryById(request.getId());
        if (Objects.isNull(existing) || Objects.equals(DEL_FLAG_DELETED, existing.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.5", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        validateUpsertFields(request);
        RightHandAiModel model = selectModelForValidation(request.getModelId());
        ensureUniqueVoiceCode(request.getModelId(), request.getVoiceCode(), request.getId());
        validateTagArrays(request, model);

        RightHandAiVoiceLibrary update = new RightHandAiVoiceLibrary();
        update.setId(request.getId());
        applyUpsert(update, request);
        update.setProviderId(model.getProviderId());
        if (StrUtil.isNotBlank(request.getStatus())) {
            update.setStatus(normalizeStatus(request.getStatus(), existing.getStatus()));
        }
        update.setUpdateBy(SecurityUtils.getUsername());
        update.setUpdateTime(new Date());
        int rows = rightHandAiVoiceLibraryService.updateRightHandAiVoiceLibrary(update);
        if (rows <= 0) {
            log.warn(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.6", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void updateVoiceStatus(VoiceLibraryStatusRequest request) {
        if (Objects.isNull(request) || Objects.isNull(request.getId())) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.7"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (!Objects.equals(STATUS_ENABLED, request.getStatus())
                && !Objects.equals(STATUS_DISABLED, request.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.8",
                    request.getStatus()));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.50"));
        }
        RightHandAiVoiceLibrary existing =
                rightHandAiVoiceLibraryService.selectRightHandAiVoiceLibraryById(request.getId());
        if (Objects.isNull(existing) || Objects.equals(DEL_FLAG_DELETED, existing.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.9", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        RightHandAiVoiceLibrary update = new RightHandAiVoiceLibrary();
        update.setId(request.getId());
        update.setStatus(request.getStatus());
        update.setUpdateBy(SecurityUtils.getUsername());
        update.setUpdateTime(new Date());
        rightHandAiVoiceLibraryService.updateRightHandAiVoiceLibrary(update);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteVoices(Long[] ids) {
        if (ids == null || ids.length == 0) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.10"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (ids.length > VoiceLibraryConstants.DELETE_BATCH_MAX) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.11", ids.length));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.1"));
        }
        for (Long id : ids) {
            if (Objects.isNull(id) || id <= 0) {
                log.info(Messages.get(
                        "log.application_core.voice.service.impl.voice_library_business_service_impl.12", id));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
            }
        }
        String operator = SecurityUtils.getUsername();
        Date now = new Date();
        for (Long id : ids) {
            RightHandAiVoiceLibrary entity = new RightHandAiVoiceLibrary();
            entity.setId(id);
            entity.setDelFlag(DEL_FLAG_DELETED);
            entity.setUpdateBy(operator);
            entity.setUpdateTime(now);
            rightHandAiVoiceLibraryService.updateById(entity);
        }
    }

    @Override
    public VoiceTagBundleVO buildTagBundle() {
        VoiceTagBundleVO bundle = new VoiceTagBundleVO();
        bundle.setCharacterTypes(
                toTagItems(voiceTagBusinessService.listActiveTagsByType(VoiceLibraryConstants.TAG_TYPE_CHARACTER)));
        bundle.setVoiceStyles(
                toTagItems(voiceTagBusinessService.listActiveTagsByType(VoiceLibraryConstants.TAG_TYPE_VOICE_STYLE)));
        bundle.setToneTags(
                toTagItems(voiceTagBusinessService.listActiveTagsByType(VoiceLibraryConstants.TAG_TYPE_TONE)));
        bundle.setEmotionTags(loadEmotionItems());
        bundle.setEnums(buildEnumsMap());
        return bundle;
    }

    private IPage<VoiceLibraryVO> listInternal(VoiceLibraryListRequest request, boolean clientMode) {
        VoiceLibraryListRequest req = Objects.isNull(request) ? new VoiceLibraryListRequest() : request;
        int pageNum = Objects.isNull(req.getPageNum()) || req.getPageNum() < 1 ? DEFAULT_PAGE_NUM : req.getPageNum();
        int pageSize = normalizePageSize(req.getPageSize());

        LambdaQueryWrapper<RightHandAiVoiceLibrary> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAiVoiceLibrary::getId,
                RightHandAiVoiceLibrary::getProviderId,
                RightHandAiVoiceLibrary::getModelId,
                RightHandAiVoiceLibrary::getVoiceCode,
                RightHandAiVoiceLibrary::getVoiceName,
                RightHandAiVoiceLibrary::getAvatarUrl,
                RightHandAiVoiceLibrary::getSampleUrl,
                RightHandAiVoiceLibrary::getSampleText,
                RightHandAiVoiceLibrary::getLanguage,
                RightHandAiVoiceLibrary::getGender,
                RightHandAiVoiceLibrary::getAgeRange,
                RightHandAiVoiceLibrary::getCharacterTypes,
                RightHandAiVoiceLibrary::getVoiceStyles,
                RightHandAiVoiceLibrary::getToneTags,
                RightHandAiVoiceLibrary::getEmotionTags,
                RightHandAiVoiceLibrary::getSupportsEmotion,
                RightHandAiVoiceLibrary::getSupportsSpeed,
                RightHandAiVoiceLibrary::getSupportsPitch,
                RightHandAiVoiceLibrary::getDefaultSpeed,
                RightHandAiVoiceLibrary::getDefaultPitch,
                RightHandAiVoiceLibrary::getSampleRate,
                RightHandAiVoiceLibrary::getAudioFormat,
                RightHandAiVoiceLibrary::getSortOrder,
                RightHandAiVoiceLibrary::getStatus,
                RightHandAiVoiceLibrary::getRemark,
                RightHandAiVoiceLibrary::getDelFlag,
                RightHandAiVoiceLibrary::getOfflineTime,
                RightHandAiVoiceLibrary::getCreateBy,
                RightHandAiVoiceLibrary::getCreateTime,
                RightHandAiVoiceLibrary::getUpdateBy,
                RightHandAiVoiceLibrary::getUpdateTime);
        if (clientMode) {
            wrapper.eq(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_NORMAL);
            wrapper.eq(RightHandAiVoiceLibrary::getStatus, STATUS_ENABLED);
            wrapper.gt(RightHandAiVoiceLibrary::getOfflineTime, new Date());
            Set<Long> visibleModelIds = loadClientVisibleModelIds();
            if (CollectionUtil.isEmpty(visibleModelIds)) {
                Page<VoiceLibraryVO> emptyPage = new Page<>(pageNum, pageSize, 0);
                emptyPage.setRecords(new ArrayList<>());
                return emptyPage;
            }
            wrapper.in(RightHandAiVoiceLibrary::getModelId, visibleModelIds);
        } else {
            if (StrUtil.isNotBlank(req.getDelFlag())) {
                wrapper.eq(RightHandAiVoiceLibrary::getDelFlag, req.getDelFlag());
            }
            if (StrUtil.isNotBlank(req.getStatus())) {
                wrapper.eq(RightHandAiVoiceLibrary::getStatus, req.getStatus());
            }
        }
        if (Objects.nonNull(req.getProviderId())) {
            wrapper.eq(RightHandAiVoiceLibrary::getProviderId, req.getProviderId());
        }
        if (Objects.nonNull(req.getModelId())) {
            wrapper.eq(RightHandAiVoiceLibrary::getModelId, req.getModelId());
        }
        if (StrUtil.isNotBlank(req.getLanguage())) {
            wrapper.eq(RightHandAiVoiceLibrary::getLanguage, req.getLanguage());
        }
        if (StrUtil.isNotBlank(req.getGender())) {
            wrapper.eq(RightHandAiVoiceLibrary::getGender, req.getGender());
        }
        if (StrUtil.isNotBlank(req.getAgeRange())) {
            wrapper.eq(RightHandAiVoiceLibrary::getAgeRange, req.getAgeRange());
        }
        if (StrUtil.isNotBlank(req.getVoiceName())) {
            wrapper.like(RightHandAiVoiceLibrary::getVoiceName, req.getVoiceName());
        }
        if (StrUtil.isNotBlank(req.getVoiceCode())) {
            wrapper.like(RightHandAiVoiceLibrary::getVoiceCode, req.getVoiceCode());
        }
        if (StrUtil.isNotBlank(req.getCharacterType())) {
            wrapper.like(RightHandAiVoiceLibrary::getCharacterTypes, jsonArrayElementLike(req.getCharacterType()));
        }
        if (StrUtil.isNotBlank(req.getVoiceStyle())) {
            wrapper.like(RightHandAiVoiceLibrary::getVoiceStyles, jsonArrayElementLike(req.getVoiceStyle()));
        }
        if (StrUtil.isNotBlank(req.getToneTag())) {
            wrapper.like(RightHandAiVoiceLibrary::getToneTags, jsonArrayElementLike(req.getToneTag()));
        }
        if (StrUtil.isNotBlank(req.getEmotionTag())) {
            wrapper.like(RightHandAiVoiceLibrary::getEmotionTags, jsonArrayElementLike(req.getEmotionTag()));
        }
        wrapper.orderByDesc(RightHandAiVoiceLibrary::getSortOrder).orderByDesc(RightHandAiVoiceLibrary::getId);

        Page<RightHandAiVoiceLibrary> page = new Page<>(pageNum, pageSize);
        IPage<RightHandAiVoiceLibrary> result = rightHandAiVoiceLibraryService.page(page, wrapper);

        List<VoiceLibraryVO> voList = new ArrayList<>();
        for (RightHandAiVoiceLibrary entity : result.getRecords()) {
            voList.add(toVO(entity, clientMode));
        }
        if (!clientMode) {
            enrichProviderModelName(voList);
        }

        Page<VoiceLibraryVO> voPage = new Page<>(result.getCurrent(), result.getSize(), result.getTotal());
        voPage.setRecords(voList);
        return voPage;
    }

    private Set<Long> loadClientVisibleModelIds() {
        LambdaQueryWrapper<RightHandAiProvider> pw = Wrappers.lambdaQuery();
        pw.select(RightHandAiProvider::getId);
        pw.eq(RightHandAiProvider::getStatus, STATUS_ENABLED);
        pw.eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL);
        Set<Long> enabledProviderIds = new HashSet<>();
        for (RightHandAiProvider p : rightHandAiProviderService.list(pw)) {
            enabledProviderIds.add(p.getId());
        }
        if (CollectionUtil.isEmpty(enabledProviderIds)) {
            return new HashSet<>();
        }
        LambdaQueryWrapper<RightHandAiModel> mw = Wrappers.lambdaQuery();
        mw.select(RightHandAiModel::getId, RightHandAiModel::getProviderId);
        mw.eq(RightHandAiModel::getStatus, STATUS_ENABLED);
        mw.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        mw.in(RightHandAiModel::getProviderId, enabledProviderIds);
        Set<Long> modelIds = new HashSet<>();
        for (RightHandAiModel m : rightHandAiModelService.list(mw)) {
            modelIds.add(m.getId());
        }
        return modelIds;
    }

    private void validateUpsertFields(VoiceLibraryUpsertRequest request) {
        if (Objects.isNull(request)) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.13"));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (StrUtil.isBlank(request.getVoiceName())
                || request.getVoiceName().trim().length() > VoiceLibraryConstants.VOICE_NAME_MAX_LEN) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.14"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.2"));
        }
        if (StrUtil.isBlank(request.getVoiceCode())
                || request.getVoiceCode().length() > VoiceLibraryConstants.VOICE_CODE_MAX_LEN) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.15"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.3"));
        }
        if (!VoiceLibraryConstants.LANGUAGES.contains(request.getLanguage())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.16",
                    request.getLanguage()));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.4"));
        }
        if (!VoiceLibraryConstants.GENDERS.contains(request.getGender())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.17",
                    request.getGender()));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.5"));
        }
        if (!VoiceLibraryConstants.AGE_RANGES.contains(request.getAgeRange())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.18",
                    request.getAgeRange()));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.6"));
        }
        if (StrUtil.isNotBlank(request.getAvatarUrl())
                && !(request.getAvatarUrl().startsWith(URL_PREFIX_HTTP)
                        || request.getAvatarUrl().startsWith(URL_PREFIX_HTTPS))) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.19"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.7"));
        }
        if (StrUtil.isNotBlank(request.getAvatarUrl())
                && request.getAvatarUrl().length() > VoiceLibraryConstants.URL_MAX_LEN) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.20"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.8"));
        }
        if (StrUtil.isNotBlank(request.getSampleUrl())
                && !(request.getSampleUrl().startsWith(URL_PREFIX_HTTP)
                        || request.getSampleUrl().startsWith(URL_PREFIX_HTTPS))) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.21"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.9"));
        }
        if (StrUtil.isNotBlank(request.getSampleUrl())
                && request.getSampleUrl().length() > VoiceLibraryConstants.URL_MAX_LEN) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.22"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.10"));
        }
        if (StrUtil.isNotBlank(request.getSampleText())
                && request.getSampleText().length() > VoiceLibraryConstants.URL_MAX_LEN) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.23"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.11"));
        }
        if (Objects.nonNull(request.getDefaultSpeed())) {
            BigDecimal v = request.getDefaultSpeed();
            if (v.compareTo(VoiceLibraryConstants.SPEED_MIN) < 0 || v.compareTo(VoiceLibraryConstants.SPEED_MAX) > 0) {
                log.info(Messages.get(
                        "log.application_core.voice.service.impl.voice_library_business_service_impl.24", v));
                throw new ServiceException(Messages.get(
                        "error.application_core.voice.service.impl.voice_library_business_service_impl.12"));
            }
        }
        if (Objects.nonNull(request.getDefaultPitch())) {
            BigDecimal v = request.getDefaultPitch();
            if (v.compareTo(VoiceLibraryConstants.PITCH_MIN) < 0 || v.compareTo(VoiceLibraryConstants.PITCH_MAX) > 0) {
                log.info(Messages.get(
                        "log.application_core.voice.service.impl.voice_library_business_service_impl.25", v));
                throw new ServiceException(Messages.get(
                        "error.application_core.voice.service.impl.voice_library_business_service_impl.13"));
            }
        }
        if (Objects.nonNull(request.getSampleRate())
                && !VoiceLibraryConstants.SAMPLE_RATES.contains(request.getSampleRate())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.26",
                    request.getSampleRate()));
            throw new ServiceException(
                    Messages.get("error.application_core.tokendance.provider.audio.token_dance_audio_payloads.6"));
        }
        if (StrUtil.isNotBlank(request.getAudioFormat())
                && !VoiceLibraryConstants.AUDIO_FORMATS.contains(request.getAudioFormat())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.27",
                    request.getAudioFormat()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.reference_audio_business_service_impl.4"));
        }
        checkTagArrayShape(request.getCharacterTypes(), "角色类型");
        checkTagArrayShape(request.getVoiceStyles(), "使用场景");
        checkTagArrayShape(request.getToneTags(), "音调");
        checkTagArrayShape(request.getEmotionTags(), "情感");
    }

    private void checkTagArrayShape(List<String> tags, String label) {
        if (CollectionUtil.isEmpty(tags)) {
            return;
        }
        if (tags.size() > VoiceLibraryConstants.TAG_ARRAY_MAX_SIZE) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.28",
                    label,
                    tags.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.14"));
        }
        for (String t : tags) {
            if (StrUtil.isBlank(t) || t.length() > VoiceLibraryConstants.TAG_ELEMENT_MAX_LEN) {
                log.info(Messages.get(
                        "log.application_core.voice.service.impl.voice_library_business_service_impl.29", label, t));
                throw new ServiceException(
                        Messages.get("error.application_core.script.service.impl.script_split_service_impl.11"));
            }
        }
    }

    private RightHandAiModel selectModelForValidation(Long modelId) {
        if (Objects.isNull(modelId) || modelId <= 0) {
            log.info(Messages.get("log.application_core.voice.service.impl.voice_library_business_service_impl.30"));
            throw new ServiceException(
                    Messages.get("error.application_core.voice.service.impl.voice_library_business_service_impl.15"));
        }
        LambdaQueryWrapper<RightHandAiModel> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAiModel::getId,
                RightHandAiModel::getProviderId,
                RightHandAiModel::getStatus,
                RightHandAiModel::getDelFlag);
        wrapper.eq(RightHandAiModel::getId, modelId);
        wrapper.last("LIMIT 1");
        RightHandAiModel model =
                rightHandAiModelService.list(wrapper).stream().findFirst().orElse(null);
        if (Objects.isNull(model)) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.31", modelId));
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        modelCapabilities.hydrate(model);
        if (!Objects.equals(STATUS_ENABLED, model.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.32",
                    modelId,
                    model.getStatus()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.12"));
        }
        if (Objects.equals("1", model.getDelFlag()) || Objects.equals("2", model.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.33",
                    modelId,
                    model.getDelFlag()));
            throw new ServiceException(
                    Messages.get("error.application_core.canvas.model.canvas_model_library_service.2"));
        }
        if (Objects.isNull(model.getProviderId())) {
            log.error(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.34", modelId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }
        return model;
    }

    private void ensureUniqueVoiceCode(Long modelId, String voiceCode, Long selfId) {
        LambdaQueryWrapper<RightHandAiVoiceLibrary> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandAiVoiceLibrary::getId,
                RightHandAiVoiceLibrary::getModelId,
                RightHandAiVoiceLibrary::getVoiceCode,
                RightHandAiVoiceLibrary::getDelFlag);
        wrapper.eq(RightHandAiVoiceLibrary::getModelId, modelId);
        wrapper.eq(RightHandAiVoiceLibrary::getVoiceCode, voiceCode);
        wrapper.eq(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.last("LIMIT 1");
        RightHandAiVoiceLibrary conflict = rightHandAiVoiceLibraryService.list(wrapper).stream()
                .findFirst()
                .orElse(null);
        if (Objects.nonNull(conflict) && !Objects.equals(conflict.getId(), selfId)) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.35",
                    modelId,
                    voiceCode,
                    conflict.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.platform.service.impl.right_hand_ai_model_service_impl.1"));
        }
    }

    private void validateTagArrays(VoiceLibraryUpsertRequest request, RightHandAiModel model) {
        List<String> missing = voiceTagBusinessService.findMissingTagCodes(
                VoiceLibraryConstants.TAG_TYPE_CHARACTER, request.getCharacterTypes());
        if (CollectionUtil.isNotEmpty(missing)) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.36", missing));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.script_split_service_impl.11"));
        }
        missing = voiceTagBusinessService.findMissingTagCodes(
                VoiceLibraryConstants.TAG_TYPE_VOICE_STYLE, request.getVoiceStyles());
        if (CollectionUtil.isNotEmpty(missing)) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.37", missing));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.script_split_service_impl.11"));
        }
        missing =
                voiceTagBusinessService.findMissingTagCodes(VoiceLibraryConstants.TAG_TYPE_TONE, request.getToneTags());
        if (CollectionUtil.isNotEmpty(missing)) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.38", missing));
            throw new ServiceException(
                    Messages.get("error.application_core.script.service.impl.script_split_service_impl.11"));
        }
        if (CollectionUtil.isNotEmpty(request.getEmotionTags())) {
            List<String> supported =
                    VoiceEmotionCapability.parseModelEmotions(Objects.isNull(model) ? null : model.getCapabilityJson());
            if (CollectionUtil.isEmpty(supported)) {
                log.info(Messages.get(
                        "log.application_core.voice.service.impl.voice_library_business_service_impl.39",
                        Objects.isNull(model) ? null : model.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.voice.service.impl.voice_library_business_service_impl.16"));
            }
            for (String code : request.getEmotionTags()) {
                if (!supported.contains(code)) {
                    log.info(Messages.get(
                            "log.application_core.voice.service.impl.voice_library_business_service_impl.40",
                            code,
                            model.getId(),
                            supported));
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.5"));
                }
            }
        }
    }

    private void applyUpsert(RightHandAiVoiceLibrary entity, VoiceLibraryUpsertRequest request) {
        entity.setModelId(request.getModelId());
        entity.setVoiceCode(StrUtil.trim(request.getVoiceCode()));
        entity.setVoiceName(request.getVoiceName().trim());
        entity.setAvatarUrl(blankToNull(request.getAvatarUrl()));
        entity.setSampleUrl(blankToNull(request.getSampleUrl()));
        entity.setSampleText(blankToNull(request.getSampleText()));
        entity.setLanguage(request.getLanguage());
        entity.setGender(request.getGender());
        entity.setAgeRange(request.getAgeRange());
        entity.setCharacterTypes(toJsonArray(request.getCharacterTypes()));
        entity.setVoiceStyles(toJsonArray(request.getVoiceStyles()));
        entity.setToneTags(toJsonArray(request.getToneTags()));
        entity.setEmotionTags(toJsonArray(request.getEmotionTags()));
        entity.setSupportsEmotion(
                Objects.isNull(request.getSupportsEmotion()) ? Boolean.FALSE : request.getSupportsEmotion());
        entity.setSupportsSpeed(
                Objects.isNull(request.getSupportsSpeed()) ? Boolean.FALSE : request.getSupportsSpeed());
        entity.setSupportsPitch(
                Objects.isNull(request.getSupportsPitch()) ? Boolean.FALSE : request.getSupportsPitch());
        entity.setDefaultSpeed(
                Objects.isNull(request.getDefaultSpeed()) ? new BigDecimal("1.0") : request.getDefaultSpeed());
        entity.setDefaultPitch(
                Objects.isNull(request.getDefaultPitch()) ? new BigDecimal("0") : request.getDefaultPitch());
        entity.setSampleRate(request.getSampleRate());
        entity.setAudioFormat(blankToNull(request.getAudioFormat()));
        entity.setOfflineTime(parseOfflineTime(request.getOfflineTime()));
        entity.setSortOrder(Objects.isNull(request.getSortOrder()) ? 0 : request.getSortOrder());
        entity.setRemark(blankToNull(request.getRemark()));
    }

    private VoiceLibraryVO toVO(RightHandAiVoiceLibrary entity, boolean clientMode) {
        VoiceLibraryVO vo = new VoiceLibraryVO();
        vo.setId(entity.getId());
        vo.setProviderId(entity.getProviderId());
        vo.setModelId(entity.getModelId());
        vo.setVoiceCode(entity.getVoiceCode());
        vo.setVoiceName(entity.getVoiceName());
        vo.setAvatarUrl(entity.getAvatarUrl());
        vo.setSampleUrl(entity.getSampleUrl());
        vo.setSampleText(entity.getSampleText());
        vo.setLanguage(entity.getLanguage());
        vo.setGender(entity.getGender());
        vo.setAgeRange(entity.getAgeRange());
        vo.setCharacterTypes(parseJsonArray(entity.getCharacterTypes()));
        vo.setVoiceStyles(parseJsonArray(entity.getVoiceStyles()));
        vo.setToneTags(parseJsonArray(entity.getToneTags()));
        vo.setEmotionTags(parseJsonArray(entity.getEmotionTags()));
        vo.setSupportsEmotion(entity.getSupportsEmotion());
        vo.setSupportsSpeed(entity.getSupportsSpeed());
        vo.setSupportsPitch(entity.getSupportsPitch());
        vo.setDefaultSpeed(entity.getDefaultSpeed());
        vo.setDefaultPitch(entity.getDefaultPitch());
        vo.setSampleRate(entity.getSampleRate());
        vo.setAudioFormat(entity.getAudioFormat());
        vo.setOfflineTime(entity.getOfflineTime());
        vo.setSortOrder(entity.getSortOrder());
        if (!clientMode) {
            vo.setStatus(entity.getStatus());
            vo.setDelFlag(entity.getDelFlag());
            vo.setRemark(entity.getRemark());
            vo.setCreateTime(entity.getCreateTime());
            vo.setUpdateTime(entity.getUpdateTime());
        }
        return vo;
    }

    private void enrichProviderModelName(List<VoiceLibraryVO> voList) {
        if (CollectionUtil.isEmpty(voList)) {
            return;
        }
        Set<Long> providerIds = new HashSet<>();
        Set<Long> modelIds = new HashSet<>();
        for (VoiceLibraryVO vo : voList) {
            if (Objects.nonNull(vo.getProviderId())) providerIds.add(vo.getProviderId());
            if (Objects.nonNull(vo.getModelId())) modelIds.add(vo.getModelId());
        }
        Map<Long, String> providerNameMap = new HashMap<>();
        Map<Long, String> modelNameMap = new HashMap<>();
        if (!providerIds.isEmpty()) {
            LambdaQueryWrapper<RightHandAiProvider> pw = Wrappers.lambdaQuery();
            pw.select(RightHandAiProvider::getId, RightHandAiProvider::getProviderName);
            pw.in(RightHandAiProvider::getId, providerIds);
            for (RightHandAiProvider p : rightHandAiProviderService.list(pw)) {
                providerNameMap.put(p.getId(), p.getProviderName());
            }
        }
        if (!modelIds.isEmpty()) {
            LambdaQueryWrapper<RightHandAiModel> mw = Wrappers.lambdaQuery();
            mw.select(RightHandAiModel::getId, RightHandAiModel::getModelName);
            mw.in(RightHandAiModel::getId, modelIds);
            for (RightHandAiModel m : rightHandAiModelService.list(mw)) {
                modelNameMap.put(m.getId(), m.getModelName());
            }
        }
        for (VoiceLibraryVO vo : voList) {
            vo.setProviderName(providerNameMap.get(vo.getProviderId()));
            vo.setModelName(modelNameMap.get(vo.getModelId()));
        }
    }

    private List<VoiceTagItemVO> toTagItems(List<RightHandAiVoiceTag> tags) {
        List<VoiceTagItemVO> list = new ArrayList<>();
        if (CollectionUtil.isEmpty(tags)) {
            return list;
        }
        for (RightHandAiVoiceTag tag : tags) {
            VoiceTagItemVO item = new VoiceTagItemVO();
            item.setTagCode(tag.getTagCode());
            item.setTagName(tag.getTagName());
            list.add(item);
        }
        return list;
    }

    private List<VoiceTagItemVO> loadEmotionItems() {
        LambdaQueryWrapper<RightHandAiModel> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandAiModel::getId, RightHandAiModel::getHeartRouteKey);
        wrapper.eq(RightHandAiModel::getModelType, MODEL_TYPE_AUDIO);
        wrapper.eq(RightHandAiModel::getStatus, STATUS_ENABLED);
        wrapper.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
        List<RightHandAiModel> models = rightHandAiModelService.list(wrapper);
        modelCapabilities.hydrate(models);

        List<VoiceTagItemVO> list = new ArrayList<>();
        Set<String> seen = new HashSet<>();
        for (RightHandAiModel model : models) {
            for (String code : VoiceEmotionCapability.parseModelEmotions(model.getCapabilityJson())) {
                if (seen.add(code)) {
                    VoiceTagItemVO item = new VoiceTagItemVO();
                    item.setTagCode(code);
                    item.setTagName(VoiceEmotionCapability.labelOf(code));
                    list.add(item);
                }
            }
        }
        return list;
    }

    private Map<String, List<VoiceEnumItemVO>> buildEnumsMap() {
        Map<String, List<VoiceEnumItemVO>> map = new LinkedHashMap<>();
        map.put("language", toEnumItems(VoiceLibraryConstants.LANGUAGE_LABELS));
        map.put("gender", toEnumItems(VoiceLibraryConstants.GENDER_LABELS));
        map.put("ageRange", toEnumItems(VoiceLibraryConstants.AGE_RANGE_LABELS));
        return map;
    }

    private List<VoiceEnumItemVO> toEnumItems(Map<String, String> labels) {
        List<VoiceEnumItemVO> list = new ArrayList<>();
        for (Map.Entry<String, String> e : labels.entrySet()) {
            list.add(new VoiceEnumItemVO(e.getKey(), e.getValue()));
        }
        return list;
    }

    private String toJsonArray(List<String> list) {
        if (CollectionUtil.isEmpty(list)) {
            return "[]";
        }
        JSONArray arr = new JSONArray();
        for (String item : list) {
            if (StrUtil.isNotBlank(item)) {
                arr.add(item);
            }
        }
        return arr.toString();
    }

    @SuppressWarnings("unchecked")
    private List<String> parseJsonArray(String json) {
        if (StrUtil.isBlank(json)) {
            return new ArrayList<>();
        }
        List<String> list = new ArrayList<>();
        try {
            Object obj = JSONUtil.parse(json);
            if (obj instanceof JSONArray) {
                for (Object item : (JSONArray) obj) {
                    if (item != null) {
                        list.add(item.toString());
                    }
                }
            }
        } catch (Exception e) {
            log.error(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.41",
                    json == null ? 0 : json.length(),
                    e.getMessage()));
        }
        return list;
    }

    private int normalizePageSize(Integer pageSize) {
        if (Objects.isNull(pageSize) || pageSize < VoiceLibraryConstants.PAGE_SIZE_MIN) {
            return DEFAULT_PAGE_SIZE;
        }
        if (pageSize > VoiceLibraryConstants.PAGE_SIZE_MAX) {
            return VoiceLibraryConstants.PAGE_SIZE_MAX;
        }
        return pageSize;
    }

    private String blankToNull(String value) {
        return StrUtil.isBlank(value) ? null : value.trim();
    }

    private Date parseOfflineTime(String raw) {
        if (StrUtil.isBlank(raw)) {
            return OFFLINE_TIME_NEVER;
        }
        String value = raw.trim();
        try {
            if (value.length() == 10) {
                return cn.hutool.core.date.DateUtil.parse(value + " 00:00:00", OFFLINE_TIME_PATTERN);
            }
            return cn.hutool.core.date.DateUtil.parse(value, OFFLINE_TIME_PATTERN);
        } catch (Exception e) {
            log.info(Messages.get(
                    "log.application_core.voice.service.impl.voice_library_business_service_impl.42",
                    value,
                    OFFLINE_TIME_NEVER_STR));
            return OFFLINE_TIME_NEVER;
        }
    }

    private String normalizeStatus(String status, String fallback) {
        if (Objects.equals(STATUS_ENABLED, status) || Objects.equals(STATUS_DISABLED, status)) {
            return status;
        }
        log.info(Messages.get(
                "log.application_core.voice.service.impl.voice_library_business_service_impl.43", status, fallback));
        return fallback;
    }

    private String jsonArrayElementLike(String value) {
        String safe = value.replace("\\", "\\\\").replace("\"", "\\\"");
        return "\"" + safe + "\"";
    }
}
