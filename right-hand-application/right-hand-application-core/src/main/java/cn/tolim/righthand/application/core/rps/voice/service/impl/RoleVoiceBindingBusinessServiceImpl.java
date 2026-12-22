package cn.tolim.righthand.application.core.rps.voice.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.asset.audio.service.impl.PersonalVoiceAssetService;
import cn.tolim.righthand.application.core.heart.HeartModelCapabilityHydrator;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioAsset;
import cn.tolim.righthand.application.core.platform.domain.RightHandReferenceAudio;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandReferenceAudioService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.rps.voice.dto.RoleVoiceBindRequest;
import cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceBindingBusinessService;
import cn.tolim.righthand.application.core.rps.voice.vo.RoleVoiceBindingVO;
import cn.tolim.righthand.application.core.voice.util.VoiceEmotionCapability;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.math.BigDecimal;
import java.util.Collection;
import java.util.Collections;
import java.util.Date;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RoleVoiceBindingBusinessServiceImpl implements IRoleVoiceBindingBusinessService {
    private static final String DEL_FLAG_NORMAL = "0";

    private static final String DEL_FLAG_DELETED = "2";

    private static final String STATUS_NORMAL = "0";

    private static final String STATUS_DISABLED = "1";

    private static final String ASSET_TYPE_CHARACTER = "character";

    private static final long EPISODE_ID_NONE = 0L;

    private static final BigDecimal SPEED_MIN = new BigDecimal("0.50");
    private static final BigDecimal SPEED_MAX = new BigDecimal("2.00");

    private static final BigDecimal PITCH_MIN = new BigDecimal("-12.00");
    private static final BigDecimal PITCH_MAX = new BigDecimal("12.00");

    @Resource
    private IRightHandRoleVoiceBindingService bindingService;

    @Resource
    private IRightHandRolePropSceneService rpsService;

    @Resource
    private IRightHandAiVoiceLibraryService voiceLibraryService;

    @Resource
    private IRightHandAiModelService aiModelService;

    @Resource
    private HeartModelCapabilityHydrator modelCapabilities;

    @Resource
    private IRightHandAiProviderService aiProviderService;

    @Resource
    private IRightHandReferenceAudioService referenceAudioService;

    @Resource
    private PersonalVoiceAssetService personalVoiceAssets;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public RoleVoiceBindingVO bindVoice(RoleVoiceBindRequest request, Long userId) {
        if (Objects.isNull(request) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1"));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1"));
        }
        RightHandRolePropScene asset = loadOwnedCharacter(request.getAssetId(), userId);

        boolean personal = request.getPersonalAudioAssetId() != null;
        if (personal == (request.getVoiceLibraryId() != null) || (personal && request.getReferenceAudioId() != null)) {
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.2"));
        }
        if (personal) return bindPersonalVoice(asset, request.getPersonalAudioAssetId(), userId);
        RightHandAiVoiceLibrary voice = loadActiveVoiceLibrary(request.getVoiceLibraryId());

        validateOverrideSpeed(request.getOverrideSpeed());
        validateOverridePitch(request.getOverridePitch());
        validateOverrideEmotion(request.getOverrideEmotion(), voice);

        RightHandRoleVoiceBinding existing = findActiveBinding(request.getAssetId());
        Date now = DateUtils.getNowDate();
        String operator = String.valueOf(userId);
        RightHandRoleVoiceBinding entity = Objects.nonNull(existing) ? existing : new RightHandRoleVoiceBinding();
        String previousSampleUrl = Objects.nonNull(existing) ? existing.getSampleUrl() : null;

        entity.setAssetId(asset.getId());
        entity.setProjectId(asset.getProjectId());
        entity.setEpisodeId(asset.getEpisodeId());
        entity.setUserId(userId);

        fillBindingFromVoice(entity, voice);

        RightHandReferenceAudio referenceAudio = loadOwnedReferenceAudio(
                request.getReferenceAudioId(), userId, asset.getProjectId(), asset.getEpisodeId());
        fillBindingFromReferenceAudio(entity, referenceAudio);

        entity.setOverrideSpeed(request.getOverrideSpeed());
        entity.setOverridePitch(request.getOverridePitch());
        entity.setOverrideEmotion(
                StrUtil.isBlank(request.getOverrideEmotion())
                        ? null
                        : request.getOverrideEmotion().trim());

        entity.setStatus(STATUS_NORMAL);
        entity.setDelFlag(DEL_FLAG_NORMAL);
        entity.setUpdateBy(operator);
        entity.setUpdateTime(now);

        boolean ok;
        try {
            if (Objects.isNull(existing)) {
                entity.setCreateBy(operator);
                entity.setCreateTime(now);
                ok = bindingService.save(entity);
            } else {
                ok = updateBinding(entity, previousSampleUrl);
            }
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.2",
                            request.getAssetId(),
                            request.getVoiceLibraryId(),
                            userId,
                            e.getMessage()),
                    e);
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1"));
        }
        if (!ok) {
            log.error(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.3",
                    request.getAssetId(),
                    request.getVoiceLibraryId(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1"));
        }
        log.info(Messages.get(
                "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.4",
                entity.getAssetId(),
                entity.getVoiceLibraryId(),
                entity.getId(),
                userId));

        return toVO(entity, voice, true);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unbindVoice(Long assetId, Long userId) {
        if (Objects.isNull(assetId) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.5"));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.3"));
        }
        loadOwnedCharacter(assetId, userId);

        RightHandRoleVoiceBinding existing = findActiveBinding(assetId);
        if (Objects.isNull(existing)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.6",
                    assetId,
                    userId));
            return;
        }
        RightHandRoleVoiceBinding update = new RightHandRoleVoiceBinding();
        update.setId(existing.getId());
        update.setDelFlag(DEL_FLAG_DELETED);
        update.setUpdateBy(String.valueOf(userId));
        update.setUpdateTime(DateUtils.getNowDate());
        boolean ok;
        try {
            ok = bindingService.updateById(update);
        } catch (Exception e) {
            log.error(
                    Messages.get(
                            "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.7",
                            assetId,
                            existing.getId(),
                            userId,
                            e.getMessage()),
                    e);
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.3"));
        }
        if (!ok) {
            log.error(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.8",
                    assetId,
                    existing.getId(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.3"));
        }
        log.info(Messages.get(
                "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.9",
                assetId,
                existing.getId(),
                userId));
    }

    @Override
    public RoleVoiceBindingVO queryByAssetId(Long assetId, Long userId) {
        if (Objects.isNull(assetId) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.10"));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.4"));
        }
        loadOwnedCharacter(assetId, userId);

        RightHandRoleVoiceBinding binding = findActiveBinding(assetId);
        if (Objects.isNull(binding)) {
            return null;
        }
        if (binding.getPersonalAudioAssetId() != null) {
            Long id = binding.getPersonalAudioAssetId();
            return toPersonalVO(
                    binding, personalVoiceAssets.findOwned(List.of(id), userId).get(id));
        }
        RightHandAiVoiceLibrary voice = voiceLibraryService.getById(binding.getVoiceLibraryId());
        boolean usable = Objects.nonNull(voice)
                && Boolean.TRUE.equals(
                        resolveVoiceUsableMap(Collections.singletonList(voice)).get(voice.getId()));
        return toVO(binding, voice, usable);
    }

    @Override
    public Map<Long, RoleVoiceBindingVO> queryByAssetIds(Collection<Long> assetIds, Long userId) {
        if (CollectionUtil.isEmpty(assetIds) || Objects.isNull(userId)) {
            return Collections.emptyMap();
        }
        LambdaQueryWrapper<RightHandRoleVoiceBinding> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandRoleVoiceBinding::getId,
                RightHandRoleVoiceBinding::getAssetId,
                RightHandRoleVoiceBinding::getUserId,
                RightHandRoleVoiceBinding::getVoiceLibraryId,
                RightHandRoleVoiceBinding::getPersonalAudioAssetId,
                RightHandRoleVoiceBinding::getVoiceCode,
                RightHandRoleVoiceBinding::getVoiceName,
                RightHandRoleVoiceBinding::getAvatarUrl,
                RightHandRoleVoiceBinding::getSampleUrl,
                RightHandRoleVoiceBinding::getSampleText,
                RightHandRoleVoiceBinding::getLanguage,
                RightHandRoleVoiceBinding::getGender,
                RightHandRoleVoiceBinding::getAgeRange,
                RightHandRoleVoiceBinding::getModelId,
                RightHandRoleVoiceBinding::getProviderId,
                RightHandRoleVoiceBinding::getOverrideSpeed,
                RightHandRoleVoiceBinding::getOverridePitch,
                RightHandRoleVoiceBinding::getOverrideEmotion,
                RightHandRoleVoiceBinding::getReferenceAudioId,
                RightHandRoleVoiceBinding::getReferenceAudioUrl,
                RightHandRoleVoiceBinding::getReferenceAudioDurationMs,
                RightHandRoleVoiceBinding::getStatus,
                RightHandRoleVoiceBinding::getDelFlag);
        wrapper.in(RightHandRoleVoiceBinding::getAssetId, assetIds);
        wrapper.eq(RightHandRoleVoiceBinding::getUserId, userId);
        wrapper.eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandRoleVoiceBinding::getStatus, STATUS_NORMAL);
        List<RightHandRoleVoiceBinding> bindings = bindingService.list(wrapper);
        if (CollectionUtil.isEmpty(bindings)) {
            return Collections.emptyMap();
        }

        Set<Long> voiceIds = bindings.stream()
                .filter(binding -> binding.getPersonalAudioAssetId() == null)
                .map(RightHandRoleVoiceBinding::getVoiceLibraryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, RightHandAiVoiceLibrary> voiceMap = new HashMap<>(voiceIds.size());
        if (CollectionUtil.isNotEmpty(voiceIds)) {
            LambdaQueryWrapper<RightHandAiVoiceLibrary> vwrapper = Wrappers.lambdaQuery();
            vwrapper.select(
                    RightHandAiVoiceLibrary::getId,
                    RightHandAiVoiceLibrary::getSupportsEmotion,
                    RightHandAiVoiceLibrary::getSupportsSpeed,
                    RightHandAiVoiceLibrary::getSupportsPitch,
                    RightHandAiVoiceLibrary::getDefaultSpeed,
                    RightHandAiVoiceLibrary::getDefaultPitch,
                    RightHandAiVoiceLibrary::getOfflineTime,
                    RightHandAiVoiceLibrary::getStatus,
                    RightHandAiVoiceLibrary::getDelFlag,
                    RightHandAiVoiceLibrary::getModelId,
                    RightHandAiVoiceLibrary::getProviderId,
                    RightHandAiVoiceLibrary::getAvatarUrl,
                    RightHandAiVoiceLibrary::getSampleUrl,
                    RightHandAiVoiceLibrary::getSampleText);
            vwrapper.in(RightHandAiVoiceLibrary::getId, voiceIds);
            List<RightHandAiVoiceLibrary> voices = voiceLibraryService.list(vwrapper);
            if (CollectionUtil.isNotEmpty(voices)) {
                voiceMap =
                        voices.stream().collect(Collectors.toMap(RightHandAiVoiceLibrary::getId, v -> v, (a, b) -> a));
            }
        }
        Map<Long, Boolean> usableMap = resolveVoiceUsableMap(voiceMap.values());

        Map<Long, RightHandAudioAsset> recordings = personalVoiceAssets.findOwned(
                bindings.stream()
                        .map(RightHandRoleVoiceBinding::getPersonalAudioAssetId)
                        .filter(Objects::nonNull)
                        .distinct()
                        .toList(),
                userId);
        Map<Long, RoleVoiceBindingVO> result = new HashMap<>(bindings.size());
        for (RightHandRoleVoiceBinding b : bindings) {
            if (b.getPersonalAudioAssetId() != null) {
                result.put(b.getAssetId(), toPersonalVO(b, recordings.get(b.getPersonalAudioAssetId())));
                continue;
            }
            RightHandAiVoiceLibrary voice = voiceMap.get(b.getVoiceLibraryId());
            boolean usable = Objects.nonNull(voice) && Boolean.TRUE.equals(usableMap.get(voice.getId()));
            result.put(b.getAssetId(), toVO(b, voice, usable));
        }
        return result;
    }

    private Map<Long, Boolean> resolveVoiceUsableMap(Collection<RightHandAiVoiceLibrary> voices) {
        Map<Long, Boolean> result = new HashMap<>();
        if (CollectionUtil.isEmpty(voices)) {
            return result;
        }
        Set<Long> modelIds = new HashSet<>();
        Set<Long> providerIds = new HashSet<>();
        for (RightHandAiVoiceLibrary v : voices) {
            if (Objects.nonNull(v.getModelId())) {
                modelIds.add(v.getModelId());
            }
            if (Objects.nonNull(v.getProviderId())) {
                providerIds.add(v.getProviderId());
            }
        }
        Set<Long> enabledModelIds = new HashSet<>();
        if (CollectionUtil.isNotEmpty(modelIds)) {
            LambdaQueryWrapper<RightHandAiModel> mw = Wrappers.lambdaQuery();
            mw.select(RightHandAiModel::getId);
            mw.in(RightHandAiModel::getId, modelIds);
            mw.eq(RightHandAiModel::getStatus, STATUS_NORMAL);
            mw.eq(RightHandAiModel::getDelFlag, DEL_FLAG_NORMAL);
            for (RightHandAiModel m : aiModelService.list(mw)) {
                enabledModelIds.add(m.getId());
            }
        }
        Set<Long> enabledProviderIds = new HashSet<>();
        if (CollectionUtil.isNotEmpty(providerIds)) {
            LambdaQueryWrapper<RightHandAiProvider> pw = Wrappers.lambdaQuery();
            pw.select(RightHandAiProvider::getId);
            pw.in(RightHandAiProvider::getId, providerIds);
            pw.eq(RightHandAiProvider::getStatus, STATUS_NORMAL);
            pw.eq(RightHandAiProvider::getDelFlag, DEL_FLAG_NORMAL);
            for (RightHandAiProvider p : aiProviderService.list(pw)) {
                enabledProviderIds.add(p.getId());
            }
        }
        for (RightHandAiVoiceLibrary v : voices) {
            boolean usable = Objects.equals(STATUS_NORMAL, v.getStatus())
                    && Objects.equals(DEL_FLAG_NORMAL, v.getDelFlag())
                    && Objects.nonNull(v.getModelId())
                    && enabledModelIds.contains(v.getModelId())
                    && Objects.nonNull(v.getProviderId())
                    && enabledProviderIds.contains(v.getProviderId());
            result.put(v.getId(), usable);
        }
        return result;
    }

    private RightHandRolePropScene loadOwnedCharacter(Long assetId, Long userId) {
        RightHandRolePropScene asset = rpsService.getById(assetId);
        if (Objects.isNull(asset) || !Objects.equals(DEL_FLAG_NORMAL, asset.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.11",
                    assetId,
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.4"));
        }
        if (!Objects.equals(userId, asset.getUserId())) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.12",
                    assetId,
                    asset.getUserId(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.4"));
        }
        if (!Objects.equals(ASSET_TYPE_CHARACTER, asset.getAssetType())) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.13",
                    assetId,
                    asset.getAssetType(),
                    userId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.5"));
        }
        return asset;
    }

    private RightHandReferenceAudio loadOwnedReferenceAudio(
            Long referenceAudioId, Long userId, Long projectId, Long episodeId) {
        if (Objects.isNull(referenceAudioId)) {
            return null;
        }
        long scopedEpisodeId = Objects.isNull(episodeId) ? EPISODE_ID_NONE : episodeId;
        RightHandReferenceAudio audio = referenceAudioService
                .list(Wrappers.<RightHandReferenceAudio>lambdaQuery()
                        .select(
                                RightHandReferenceAudio::getId,
                                RightHandReferenceAudio::getAudioUrl,
                                RightHandReferenceAudio::getDurationMs)
                        .eq(RightHandReferenceAudio::getId, referenceAudioId)
                        .eq(RightHandReferenceAudio::getUserId, userId)
                        .eq(RightHandReferenceAudio::getProjectId, projectId)
                        .and(inner -> inner.eq(RightHandReferenceAudio::getEpisodeId, scopedEpisodeId)
                                .or()
                                .eq(RightHandReferenceAudio::getEpisodeId, EPISODE_ID_NONE))
                        .eq(RightHandReferenceAudio::getStatus, STATUS_NORMAL)
                        .eq(RightHandReferenceAudio::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(audio)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.14",
                    referenceAudioId,
                    userId,
                    projectId,
                    scopedEpisodeId));
            throw new RuntimeException(
                    Messages.get("error.application_core.asset.audio.service.impl.personal_voice_asset_service.1"));
        }
        return audio;
    }

    private RightHandAiVoiceLibrary loadActiveVoiceLibrary(Long voiceLibraryId) {
        RightHandAiVoiceLibrary voice = voiceLibraryService.getById(voiceLibraryId);
        if (Objects.isNull(voice) || !Objects.equals(DEL_FLAG_NORMAL, voice.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.15",
                    voiceLibraryId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.6"));
        }
        if (Objects.equals(STATUS_DISABLED, voice.getStatus())) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.16",
                    voiceLibraryId));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.6"));
        }
        Date offlineTime = voice.getOfflineTime();
        if (Objects.nonNull(offlineTime) && offlineTime.getTime() <= System.currentTimeMillis()) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.17",
                    voiceLibraryId,
                    offlineTime));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.27"));
        }
        return voice;
    }

    private void validateOverrideSpeed(BigDecimal speed) {
        if (Objects.isNull(speed)) {
            return;
        }
        if (speed.compareTo(SPEED_MIN) < 0 || speed.compareTo(SPEED_MAX) > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.18", speed));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.7"));
        }
    }

    private void validateOverridePitch(BigDecimal pitch) {
        if (Objects.isNull(pitch)) {
            return;
        }
        if (pitch.compareTo(PITCH_MIN) < 0 || pitch.compareTo(PITCH_MAX) > 0) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.19", pitch));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.8"));
        }
    }

    private void validateOverrideEmotion(String emotion, RightHandAiVoiceLibrary voice) {
        if (StrUtil.isBlank(emotion) || Objects.isNull(voice)) {
            return;
        }
        String trimmed = emotion.trim();
        if (!Boolean.TRUE.equals(voice.getSupportsEmotion())) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.20",
                    voice.getId(),
                    trimmed));
            throw new RuntimeException(Messages.get(
                    "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.9"));
        }
        if (Objects.isNull(voice.getModelId())) {
            return;
        }
        RightHandAiModel model = aiModelService
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .eq(RightHandAiModel::getId, voice.getModelId())
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(model)) {
            return;
        }
        modelCapabilities.hydrate(model);
        List<String> supported = VoiceEmotionCapability.parseModelEmotions(model.getCapabilityJson());
        if (CollectionUtil.isEmpty(supported)) {
            return;
        }
        if (!supported.contains(trimmed)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.21",
                    voice.getId(),
                    voice.getModelId(),
                    trimmed,
                    supported));
            throw new RuntimeException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.5"));
        }
    }

    private RightHandRoleVoiceBinding findActiveBinding(Long assetId) {
        LambdaQueryWrapper<RightHandRoleVoiceBinding> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandRoleVoiceBinding::getAssetId, assetId);
        wrapper.eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.last("limit 1");
        return bindingService.list(wrapper).stream().findFirst().orElse(null);
    }

    private boolean updateBinding(RightHandRoleVoiceBinding entity, String previousSampleUrl) {
        boolean sampleChanged = !Objects.equals(previousSampleUrl, entity.getSampleUrl());
        boolean referenceCleared = Objects.isNull(entity.getReferenceAudioId());
        entity.setPersonalAudioAssetId(null);
        LambdaUpdateWrapper<RightHandRoleVoiceBinding> wrapper = Wrappers.<RightHandRoleVoiceBinding>lambdaUpdate()
                .eq(RightHandRoleVoiceBinding::getId, entity.getId())
                .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL)
                .set(RightHandRoleVoiceBinding::getPersonalAudioAssetId, null);
        if (sampleChanged) {
            wrapper.set(RightHandRoleVoiceBinding::getSampleDurationMs, null);
        }
        if (referenceCleared) {
            wrapper.set(RightHandRoleVoiceBinding::getReferenceAudioId, null);
            wrapper.set(RightHandRoleVoiceBinding::getReferenceAudioUrl, null);
            wrapper.set(RightHandRoleVoiceBinding::getReferenceAudioDurationMs, null);
        }
        return bindingService.update(entity, wrapper);
    }

    private void fillBindingFromVoice(RightHandRoleVoiceBinding entity, RightHandAiVoiceLibrary voice) {
        entity.setVoiceLibraryId(voice.getId());
        entity.setVoiceCode(voice.getVoiceCode());
        entity.setVoiceName(voice.getVoiceName());
        entity.setAvatarUrl(voice.getAvatarUrl());
        entity.setSampleUrl(voice.getSampleUrl());
        entity.setSampleText(voice.getSampleText());
        entity.setLanguage(voice.getLanguage());
        entity.setGender(voice.getGender());
        entity.setAgeRange(voice.getAgeRange());
        entity.setModelId(voice.getModelId());
        entity.setProviderId(voice.getProviderId());
    }

    private void fillBindingFromReferenceAudio(RightHandRoleVoiceBinding entity, RightHandReferenceAudio audio) {
        if (Objects.isNull(audio)) {
            entity.setReferenceAudioId(null);
            entity.setReferenceAudioUrl(null);
            entity.setReferenceAudioDurationMs(null);
            return;
        }
        entity.setReferenceAudioId(audio.getId());
        entity.setReferenceAudioUrl(audio.getAudioUrl());
        entity.setReferenceAudioDurationMs(audio.getDurationMs());
    }

    private RoleVoiceBindingVO toVO(RightHandRoleVoiceBinding b, RightHandAiVoiceLibrary voice, boolean voiceUsable) {
        RoleVoiceBindingVO vo = new RoleVoiceBindingVO();
        vo.setBindingId(b.getId());
        vo.setAssetId(b.getAssetId());
        vo.setVoiceLibraryId(b.getVoiceLibraryId());
        vo.setVoiceCode(b.getVoiceCode());
        vo.setVoiceName(b.getVoiceName());
        vo.setAvatarUrl(preferLive(Objects.nonNull(voice) ? voice.getAvatarUrl() : null, b.getAvatarUrl()));
        vo.setSampleUrl(preferLive(Objects.nonNull(voice) ? voice.getSampleUrl() : null, b.getSampleUrl()));
        vo.setSampleText(preferLive(Objects.nonNull(voice) ? voice.getSampleText() : null, b.getSampleText()));
        vo.setLanguage(b.getLanguage());
        vo.setGender(b.getGender());
        vo.setAgeRange(b.getAgeRange());
        vo.setOverrideSpeed(b.getOverrideSpeed());
        vo.setOverridePitch(b.getOverridePitch());
        vo.setOverrideEmotion(b.getOverrideEmotion());
        vo.setReferenceAudioId(b.getReferenceAudioId());
        vo.setReferenceAudioUrl(b.getReferenceAudioUrl());
        vo.setReferenceAudioDurationMs(b.getReferenceAudioDurationMs());

        if (Objects.nonNull(voice)) {
            vo.setSupportsEmotion(voice.getSupportsEmotion());
            vo.setSupportsSpeed(voice.getSupportsSpeed());
            vo.setSupportsPitch(voice.getSupportsPitch());
            vo.setDefaultSpeed(voice.getDefaultSpeed());
            vo.setDefaultPitch(voice.getDefaultPitch());
            vo.setOfflineTime(voice.getOfflineTime());
            Date offlineTime = voice.getOfflineTime();
            boolean timeOffline = Objects.isNull(offlineTime) || offlineTime.getTime() <= System.currentTimeMillis();
            vo.setOffline(timeOffline || !voiceUsable);
        } else {
            vo.setOffline(Boolean.TRUE);
        }
        return vo;
    }

    private RoleVoiceBindingVO bindPersonalVoice(RightHandRolePropScene role, Long audioId, Long userId) {
        RightHandAudioAsset recording = personalVoiceAssets.requireOwned(audioId, userId);
        Date now = DateUtils.getNowDate();
        String operator = userId.toString();
        RightHandRoleVoiceBinding current = findActiveBinding(role.getId());
        if (current == null) {
            current = new RightHandRoleVoiceBinding();
            current.setAssetId(role.getId());
            current.setProjectId(role.getProjectId());
            current.setEpisodeId(role.getEpisodeId());
            current.setUserId(userId);
            current.setPersonalAudioAssetId(audioId);
            current.setStatus(STATUS_NORMAL);
            current.setDelFlag(DEL_FLAG_NORMAL);
            current.setCreateBy(operator);
            current.setCreateTime(now);
            if (!bindingService.save(current))
                throw new RuntimeException(Messages.get(
                        "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1"));
        } else {
            boolean saved = bindingService.update(Wrappers.<RightHandRoleVoiceBinding>lambdaUpdate()
                    .eq(RightHandRoleVoiceBinding::getId, current.getId())
                    .eq(RightHandRoleVoiceBinding::getUserId, userId)
                    .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL)
                    .set(RightHandRoleVoiceBinding::getPersonalAudioAssetId, audioId)
                    .set(RightHandRoleVoiceBinding::getStatus, STATUS_NORMAL)
                    .set(RightHandRoleVoiceBinding::getUpdateBy, operator)
                    .set(RightHandRoleVoiceBinding::getUpdateTime, now));
            if (!saved)
                throw new RuntimeException(Messages.get(
                        "error.application_core.rps.voice.service.impl.role_voice_binding_business_service_impl.1"));
            current.setPersonalAudioAssetId(audioId);
        }
        return toPersonalVO(current, recording);
    }

    private RoleVoiceBindingVO toPersonalVO(RightHandRoleVoiceBinding binding, RightHandAudioAsset recording) {
        RoleVoiceBindingVO result = new RoleVoiceBindingVO();
        result.setBindingId(binding.getId());
        result.setAssetId(binding.getAssetId());
        result.setPersonalAudioAssetId(binding.getPersonalAudioAssetId());
        result.setOffline(recording == null);
        if (recording != null) {
            result.setVoiceName(recording.getAssetTitle());
            result.setAvatarUrl(recording.getAvatarUrl());
            result.setSampleUrl(recording.getAudioUrl());
        }
        return result;
    }

    private String preferLive(String liveValue, String snapshotValue) {
        return StrUtil.isNotBlank(liveValue) ? liveValue : snapshotValue;
    }
}
