package cn.tolim.righthand.application.core.rps.voice.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiProvider;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiProviderService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.rps.voice.service.IRoleVoiceAutoBindService;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashSet;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.ThreadLocalRandom;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class RoleVoiceAutoBindServiceImpl implements IRoleVoiceAutoBindService {
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String STATUS_NORMAL = "0";
    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String CREATE_SOURCE_AUTO = "auto";

    private static final String VOICE_GENDER_MALE = "male";
    private static final String VOICE_GENDER_FEMALE = "female";
    private static final String VOICE_GENDER_NEUTRAL = "neutral";

    private static final List<String> AGE_BUCKET_ORDER =
            List.of("child", "teen", "young", "adult", "middle", "elderly");

    private static final List<String> PERSONA_KEYWORDS = List.of(
            "少女", "少年", "青年", "御姐", "大叔", "萝莉", "正太", "大妈", "老人", "老者", "少妇", "学生", "萌娃", "熟女", "大爷", "奶奶", "爷爷");

    @Resource
    private IRightHandRolePropSceneService rpsService;

    @Resource
    private IRightHandAiVoiceLibraryService voiceLibraryService;

    @Resource
    private IRightHandRoleVoiceBindingService bindingService;

    @Resource
    private IRightHandAiModelService modelService;

    @Resource
    private IRightHandAiProviderService providerService;

    @Override
    public void autoBindForEpisode(Long projectId, Long episodeId, Long userId) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || Objects.isNull(userId)) {
            return;
        }
        List<RightHandRolePropScene> characters = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                .eq(RightHandRolePropScene::getCreateSource, CREATE_SOURCE_AUTO)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL)
                .orderByAsc(RightHandRolePropScene::getId));
        if (CollectionUtil.isEmpty(characters)) {
            log.info(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_auto_bind_service_impl.1",
                    projectId,
                    episodeId));
            return;
        }

        List<RightHandAiVoiceLibrary> pool = loadUsableVoicePool();
        if (CollectionUtil.isEmpty(pool)) {
            log.warn(Messages.get(
                    "log.application_core.rps.voice.service.impl.role_voice_auto_bind_service_impl.2",
                    projectId,
                    episodeId));
            return;
        }

        Set<Long> usedVoiceIds = new HashSet<>();
        int bound = 0;
        for (RightHandRolePropScene role : characters) {
            try {
                RightHandAiVoiceLibrary picked = pickBestVoice(role, pool, usedVoiceIds);
                if (Objects.isNull(picked)) {
                    continue;
                }
                upsertBinding(role, picked, userId);
                usedVoiceIds.add(picked.getId());
                bound++;
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.rps.voice.service.impl.role_voice_auto_bind_service_impl.3",
                                role.getId(),
                                e.getMessage()),
                        e);
            }
        }
        log.info(Messages.get(
                "log.application_core.rps.voice.service.impl.role_voice_auto_bind_service_impl.4",
                projectId,
                episodeId,
                characters.size(),
                bound));
    }

    @Override
    public boolean rematchForCharacter(Long assetId, Long userId) {
        if (Objects.isNull(assetId) || Objects.isNull(userId)) {
            return false;
        }
        RightHandRolePropScene role = rpsService.getById(assetId);
        if (Objects.isNull(role)
                || !Objects.equals(DEL_FLAG_NORMAL, role.getDelFlag())
                || !Objects.equals(userId, role.getUserId())
                || !Objects.equals(ASSET_TYPE_CHARACTER, role.getAssetType())) {
            return false;
        }
        if (!Objects.equals(CREATE_SOURCE_AUTO, role.getCreateSource())) {
            return false;
        }
        List<RightHandAiVoiceLibrary> pool = loadUsableVoicePool();
        if (CollectionUtil.isEmpty(pool)) {
            return false;
        }
        Set<Long> usedVoiceIds = loadEpisodeUsedVoiceIds(role, userId);
        RightHandRoleVoiceBinding current = findActiveBinding(assetId);
        if (current != null && current.getPersonalAudioAssetId() != null) return false;
        RightHandAiVoiceLibrary picked = pickBestVoice(role, pool, usedVoiceIds);
        if (Objects.isNull(picked)) {
            return false;
        }
        if (Objects.nonNull(current) && Objects.equals(picked.getId(), current.getVoiceLibraryId())) {
            return false;
        }
        upsertBinding(role, picked, userId);
        return true;
    }

    private List<RightHandAiVoiceLibrary> loadUsableVoicePool() {
        List<RightHandAiVoiceLibrary> voices = voiceLibraryService.list(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                .eq(RightHandAiVoiceLibrary::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandAiVoiceLibrary::getStatus, STATUS_NORMAL)
                .gt(RightHandAiVoiceLibrary::getOfflineTime, new Date()));
        if (CollectionUtil.isEmpty(voices)) {
            return new ArrayList<>();
        }
        Set<Long> modelIds = voices.stream()
                .map(RightHandAiVoiceLibrary::getModelId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> enabledModelIds = new HashSet<>();
        if (CollectionUtil.isNotEmpty(modelIds)) {
            List<RightHandAiModel> models = modelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                    .select(RightHandAiModel::getId, RightHandAiModel::getStatus)
                    .in(RightHandAiModel::getId, modelIds));
            for (RightHandAiModel m : models) {
                if (Objects.equals(STATUS_NORMAL, m.getStatus())) {
                    enabledModelIds.add(m.getId());
                }
            }
        }
        Set<Long> providerIds = voices.stream()
                .map(RightHandAiVoiceLibrary::getProviderId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> enabledProviderIds = new HashSet<>();
        if (CollectionUtil.isNotEmpty(providerIds)) {
            List<RightHandAiProvider> providers = providerService.list(Wrappers.<RightHandAiProvider>lambdaQuery()
                    .select(RightHandAiProvider::getId, RightHandAiProvider::getStatus)
                    .in(RightHandAiProvider::getId, providerIds));
            for (RightHandAiProvider p : providers) {
                if (Objects.equals(STATUS_NORMAL, p.getStatus())) {
                    enabledProviderIds.add(p.getId());
                }
            }
        }
        return voices.stream()
                .filter(v -> Objects.nonNull(v.getModelId()) && enabledModelIds.contains(v.getModelId()))
                .filter(v -> Objects.nonNull(v.getProviderId()) && enabledProviderIds.contains(v.getProviderId()))
                .collect(Collectors.toList());
    }

    private Set<Long> loadEpisodeUsedVoiceIds(RightHandRolePropScene role, Long userId) {
        List<RightHandRoleVoiceBinding> bindings = bindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                .select(RightHandRoleVoiceBinding::getAssetId, RightHandRoleVoiceBinding::getVoiceLibraryId)
                .eq(RightHandRoleVoiceBinding::getProjectId, role.getProjectId())
                .eq(RightHandRoleVoiceBinding::getEpisodeId, role.getEpisodeId())
                .eq(RightHandRoleVoiceBinding::getUserId, userId)
                .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandRoleVoiceBinding::getStatus, STATUS_NORMAL));
        return bindings.stream()
                .map(RightHandRoleVoiceBinding::getVoiceLibraryId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private RightHandAiVoiceLibrary pickBestVoice(
            RightHandRolePropScene role, List<RightHandAiVoiceLibrary> pool, Set<Long> usedVoiceIds) {
        String targetGender = mapGender(role.getGender());
        List<RightHandAiVoiceLibrary> genderPool = pool.stream()
                .filter(v -> Objects.equals(targetGender, normalizeVoiceGender(v.getGender())))
                .collect(Collectors.toList());
        List<RightHandAiVoiceLibrary> candidates = CollectionUtil.isNotEmpty(genderPool) ? genderPool : pool;

        Integer targetBucketIdx = ageBucketIndex(parseAgeNumber(role.getAgeRange()));
        String roleText = StrUtil.nullToEmpty(role.getName()) + " " + StrUtil.nullToEmpty(role.getIntroduction());

        int bestScore = Integer.MIN_VALUE;
        List<RightHandAiVoiceLibrary> bestCandidates = new ArrayList<>();
        for (RightHandAiVoiceLibrary v : candidates) {
            int score = scoreVoice(v, targetBucketIdx, roleText, usedVoiceIds);
            if (score > bestScore) {
                bestScore = score;
                bestCandidates.clear();
                bestCandidates.add(v);
            } else if (score == bestScore) {
                bestCandidates.add(v);
            }
        }
        if (CollectionUtil.isEmpty(bestCandidates)) {
            return null;
        }
        return bestCandidates.get(ThreadLocalRandom.current().nextInt(bestCandidates.size()));
    }

    private int scoreVoice(
            RightHandAiVoiceLibrary v, Integer targetBucketIdx, String roleText, Set<Long> usedVoiceIds) {
        int score = 0;
        Integer vIdx = bucketIndexOf(v.getAgeRange());
        if (Objects.nonNull(targetBucketIdx) && Objects.nonNull(vIdx)) {
            int diff = Math.abs(vIdx - targetBucketIdx);
            if (diff == 0) {
                score += 3;
            } else if (diff == 1) {
                score += 1;
            }
        }
        String charTypes = StrUtil.nullToEmpty(v.getCharacterTypes());
        for (String kw : PERSONA_KEYWORDS) {
            if (roleText.contains(kw) && charTypes.contains(kw)) {
                score += 2;
                break;
            }
        }
        if (StrUtil.nullToEmpty(v.getVoiceStyles()).contains("角色配音")) {
            score += 1;
        }
        if (usedVoiceIds.contains(v.getId())) {
            score -= 1000;
        }
        return score;
    }

    private String mapGender(String cnGender) {
        if (StrUtil.isBlank(cnGender)) {
            return VOICE_GENDER_NEUTRAL;
        }
        if (cnGender.contains("男")) {
            return VOICE_GENDER_MALE;
        }
        if (cnGender.contains("女")) {
            return VOICE_GENDER_FEMALE;
        }
        return VOICE_GENDER_NEUTRAL;
    }

    private String normalizeVoiceGender(String voiceGender) {
        if (VOICE_GENDER_MALE.equalsIgnoreCase(StrUtil.trimToEmpty(voiceGender))) {
            return VOICE_GENDER_MALE;
        }
        if (VOICE_GENDER_FEMALE.equalsIgnoreCase(StrUtil.trimToEmpty(voiceGender))) {
            return VOICE_GENDER_FEMALE;
        }
        return VOICE_GENDER_NEUTRAL;
    }

    private Integer parseAgeNumber(String ageRange) {
        if (StrUtil.isBlank(ageRange)) {
            return null;
        }
        String digits = ageRange.replaceAll("[^0-9]", "");
        if (StrUtil.isBlank(digits)) {
            return null;
        }
        try {
            int age = Integer.parseInt(digits);
            return age > 0 ? age : null;
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private Integer ageBucketIndex(Integer age) {
        if (Objects.isNull(age) || age <= 0) {
            return null;
        }
        if (age <= 12) {
            return 0;
        }
        if (age <= 17) {
            return 1;
        }
        if (age <= 30) {
            return 2;
        }
        if (age <= 45) {
            return 3;
        }
        if (age <= 60) {
            return 4;
        }
        return 5;
    }

    private Integer bucketIndexOf(String voiceAgeRange) {
        if (StrUtil.isBlank(voiceAgeRange)) {
            return null;
        }
        int idx = AGE_BUCKET_ORDER.indexOf(voiceAgeRange.trim().toLowerCase());
        return idx < 0 ? null : idx;
    }

    private RightHandRoleVoiceBinding findActiveBinding(Long assetId) {
        return bindingService
                .list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .eq(RightHandRoleVoiceBinding::getAssetId, assetId)
                        .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    @Transactional(rollbackFor = Exception.class)
    public void upsertBinding(RightHandRolePropScene role, RightHandAiVoiceLibrary voice, Long userId) {
        RightHandRoleVoiceBinding existing = findActiveBinding(role.getId());
        if (existing != null && existing.getPersonalAudioAssetId() != null) return;
        Date now = DateUtils.getNowDate();
        String operator = String.valueOf(userId);
        RightHandRoleVoiceBinding entity = Objects.nonNull(existing) ? existing : new RightHandRoleVoiceBinding();
        String previousSampleUrl = Objects.nonNull(existing) ? existing.getSampleUrl() : null;

        entity.setAssetId(role.getId());
        entity.setProjectId(role.getProjectId());
        entity.setEpisodeId(role.getEpisodeId());
        entity.setUserId(userId);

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

        entity.setStatus(STATUS_NORMAL);
        entity.setDelFlag(DEL_FLAG_NORMAL);
        entity.setUpdateBy(operator);
        entity.setUpdateTime(now);

        if (Objects.isNull(existing)) {
            entity.setCreateBy(operator);
            entity.setCreateTime(now);
            bindingService.save(entity);
        } else if (Objects.equals(previousSampleUrl, entity.getSampleUrl())) {
            bindingService.updateById(entity);
        } else {
            bindingService.update(
                    entity,
                    Wrappers.<RightHandRoleVoiceBinding>lambdaUpdate()
                            .eq(RightHandRoleVoiceBinding::getId, entity.getId())
                            .set(RightHandRoleVoiceBinding::getSampleDurationMs, null));
        }
    }
}
