package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.agent.AgentDefaultParamsApplier;
import cn.tolim.righthand.application.core.agent.AgentModelDefault;
import cn.tolim.righthand.application.core.agent.AgentModelResolver;
import cn.tolim.righthand.application.core.agent.AgentScene;
import cn.tolim.righthand.application.core.billing.dto.BillingCalcResult;
import cn.tolim.righthand.application.core.billing.enums.BillingConstants;
import cn.tolim.righthand.application.core.billing.service.BillingPreHoldCalculationService;
import cn.tolim.righthand.application.core.billing.service.BillingPriceMultiplierService;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.service.IAccountUpdateService;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.vo.BatchOperationResultVO;
import cn.tolim.righthand.application.core.domain.dto.GenerationParams;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.enums.CreationModeEnum;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.enums.ProjectTypeEnum;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaImageGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.MediaTaskResponse;
import cn.tolim.righthand.application.core.media.dto.MediaVideoGenerateRequest;
import cn.tolim.righthand.application.core.media.dto.PreparedMediaBillingInput;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.enums.MediaType;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.media.service.MediaBillingQuotePreparer;
import cn.tolim.righthand.application.core.media.util.ModelCapabilityResolver;
import cn.tolim.righthand.application.core.media.util.UploadedMediaPathValidator;
import cn.tolim.righthand.application.core.model.service.IAiModelBusinessService;
import cn.tolim.righthand.application.core.model.vo.AiModelVO;
import cn.tolim.righthand.application.core.platform.domain.*;
import cn.tolim.righthand.application.core.platform.mapper.RightHandUserProfileMapper;
import cn.tolim.righthand.application.core.platform.service.*;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver.DialogueSegment;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.step.service.ICreationStepService;
import cn.tolim.righthand.application.core.storyboard.dto.*;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
import cn.tolim.righthand.application.core.storyboard.support.StoryboardDurationResolver;
import cn.tolim.righthand.application.core.storyboard.support.StoryboardImageBindings;
import cn.tolim.righthand.application.core.storyboard.vo.AudioTaskVO;
import cn.tolim.righthand.application.core.storyboard.vo.GenRecordVO;
import cn.tolim.righthand.application.core.storyboard.vo.StoryboardRefImageVO;
import cn.tolim.righthand.application.core.storyboard.vo.StoryboardSpeakerVoiceVO;
import cn.tolim.righthand.application.core.storyboard.vo.StoryboardVO;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;
import cn.tolim.righthand.application.core.voice.util.DialogueTextSanitizer;
import cn.tolim.righthand.application.core.voice.util.VoiceEmotionCapability;
import cn.tolim.righthand.communal.integration.image.ManagedImageResourceValidator;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.communal.utils.StringUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.util.*;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Slf4j
@Service
public class StoryboardWorkbenchServiceImpl implements IStoryboardWorkbenchService {

    private static final String DEL_FLAG_NORMAL = "0";
    private static final String DEL_FLAG_DELETED = "1";
    private static final String STATUS_NORMAL = "0";
    private static final int SELECTED_YES = 1;
    private static final int SELECTED_NO = 0;
    private static final int GEN_STATUS_SUCCESS = 1;
    private static final String RECORD_TYPE_IMAGE = "image";
    private static final String RECORD_TYPE_VIDEO = "video";
    private static final String RECORD_TYPE_AUDIO = "audio";
    private static final int AUDIO_SOURCE_AI = 1;
    private static final int LIP_SYNC_ENABLED = 1;
    private static final int MAX_BATCH_DELETE = 200;
    private static final String FUNC_CODE_STORYBOARD_VIDEO = "main_storyboard_video";
    private static final String FUNC_CODE_STORYBOARD_VIDEO_IMAGE = "main_storyboard_video_image";
    private static final String FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO = "main_storyboard_video_multi_pro";
    private static final String FUNC_CODE_STORYBOARD_VIDEO_GRID = "main_storyboard_video_grid";

    private static final Set<String> SHOT_PARAM_KEYS = new LinkedHashSet<>(Arrays.asList(
            "镜号", "场次序号", "批内位置", "剧本内容", "画面描述", "台词", "动作状态", "叙事功能", "时间坐标", "年代坐标", "日期坐标", "气候天象", "引用信息", "景别",
            "拍摄角度", "镜头焦距", "镜头运动", "构图", "画面氛围", "音效", "色彩倾向", "光线", "曝光虚化", "镜头组", "镜头组编号", "镜头组序号", "画面说明", "时空环境",
            "镜头模式", "运镜等级", "时长估算", "镜头脚本"));

    private static final Set<String> SHOT_META_SKIP_KEYS = new HashSet<>(Arrays.asList("镜号", "场次序号", "批内位置"));

    private static final int TTS_TEXT_MAX_LENGTH = 50_000;
    private static final Set<String> TTS_AUDIO_FORMATS = Set.of("mp3", "wav", "pcm", "ogg_opus", "opus", "flac");
    private static final Set<Integer> TTS_SAMPLE_RATES = Set.of(8000, 16000, 22050, 24000, 32000, 44100, 48000);

    private static final String CHANGE_TYPE_CONSUME = "consume";
    private static final String BIZ_TYPE_CREATE = "create";

    private static final String ASSET_TYPE_CHARACTER = "character";
    private static final String VOICE_TYPE_NARRATION = "narration";
    private static final String VOICE_TYPE_DIALOGUE = "dialogue";
    private static final String VOICE_TYPE_MIXED = "mixed";
    private static final String AUDIO_STATUS_NONE = "NONE";

    private static final List<String> IMAGE_GEN_TYPES =
            Arrays.asList(GenTypeEnum.IMAGE.getValue(), GenTypeEnum.GRID.getValue());
    private static final List<String> VIDEO_GEN_TYPES = Arrays.asList(
            GenTypeEnum.I2V.getValue(),
            GenTypeEnum.MULTI.getValue(),
            GenTypeEnum.EDGE.getValue(),
            GenTypeEnum.UPLOAD_VIDEO.getValue(),
            GenTypeEnum.COMPOSE.getValue());

    private static final List<String> ORIGINAL_VIDEO_GEN_TYPES = GenTypeEnum.originalVideoValues();

    private static final List<String> COMPOSE_VIDEO_GEN_TYPES = GenTypeEnum.composeVideoValues();

    @Autowired
    private IRightHandStoryboardService rightHandStoryboardService;

    @Lazy
    @Autowired
    private IStoryboardWorkbenchService self;

    @Autowired
    private IRightHandGenRecordService rightHandGenRecordService;

    @Autowired
    private cn.tolim.righthand.application.core.media.cleanup.IMediaOssCleanupService mediaOssCleanupService;

    @Autowired
    private cn.tolim.righthand.application.core.media.cleanup.IGenerationArtifactCleanupService
            generationArtifactCleanupService;

    @Autowired
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Autowired
    private IRightHandAiModelService rightHandAiModelService;

    @Autowired
    private cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService
            rightHandAiVoiceLibraryService;

    @Autowired
    private IRightHandPromptLibService rightHandPromptLibService;

    @Autowired
    private IRightHandUserProfileService rightHandUserProfileService;

    @Autowired
    private IRightHandBalanceLogService rightHandBalanceLogService;

    @Autowired
    private RightHandUserProfileMapper rightHandUserProfileMapper;

    @Autowired
    private IAccountUpdateService accountUpdateService;

    @Autowired
    private BillingPriceMultiplierService billingPriceMultiplierService;

    @Autowired
    private ICreationStepService creationStepService;

    @Autowired
    private IMediaGenerationService mediaGenerationService;

    @Autowired
    private MediaBillingQuotePreparer mediaBillingQuotePreparer;

    @Autowired
    private BillingPreHoldCalculationService billingPreHoldCalculationService;

    @Autowired
    private BillingQuoteAssembler billingQuoteAssembler;

    @Autowired
    private IRightHandComicAssetService rightHandComicAssetService;

    @Autowired
    private IRightHandComicProjectService rightHandComicProjectService;

    @Autowired
    private IRightHandComicEpisodeService rightHandComicEpisodeService;

    @Autowired
    private AgentModelResolver agentModelResolver;

    @Autowired
    private AgentDefaultParamsApplier agentDefaultParamsApplier;

    @Autowired
    private IAiModelConfigService aiModelConfigService;

    @Autowired
    private cn.tolim.righthand.application.core.model.definition.ModelDefinitionService modelDefinitions;

    @Autowired
    private IAiModelBusinessService aiModelBusinessService;

    @Autowired
    private MediaUrlResolver mediaUrlResolver;

    @Autowired
    private StoryboardImageBindings storyboardImageBindings;

    @Autowired
    private ManagedImageResourceValidator managedImageResourceValidator;

    @Autowired
    private OssConfigManager ossConfigManager;

    @Autowired
    private cn.tolim.righthand.application.core.platform.moderation.UserImageUploadModerationGuard
            userImageUploadModerationGuard;

    @Autowired
    private StoryboardAudioReferenceResolver audioReferenceResolver;

    @Autowired
    private IRightHandRolePropSceneService rightHandRolePropSceneService;

    @Autowired
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Override
    public List<StoryboardVO> listStoryboards(StoryboardListRequest request, Long userId) {
        Long episodeId = validateProjectAndEpisode(request.getProjectId(), request.getEpisodeId(), userId);

        LambdaQueryWrapper<RightHandStoryboard> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandStoryboard::getProjectId, request.getProjectId());
        wrapper.eq(RightHandStoryboard::getUserId, userId);
        wrapper.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandStoryboard::getEpisodeId, episodeId);
        wrapper.orderByAsc(RightHandStoryboard::getSortOrder);
        List<RightHandStoryboard> list = rightHandStoryboardService.list(wrapper);
        if (cn.hutool.core.collection.CollectionUtil.isEmpty(list)) {
            return java.util.Collections.emptyList();
        }
        List<Long> storyboardIds = list.stream().map(RightHandStoryboard::getId).collect(Collectors.toList());
        Map<Long, RightHandGenRecord> finalImageRecordMap = loadFinalImageRecordsByStoryboardIds(storyboardIds, userId);
        Map<Long, RightHandGenRecord> finalVideoRecordMap = loadFinalVideoRecordsByStoryboards(list, userId);
        Map<Long, RightHandGenRecord> finalComposeVideoRecordMap =
                loadFinalComposeVideoRecordsByStoryboardIds(storyboardIds, userId);
        List<StoryboardVO> vos = list.stream()
                .map(s -> {
                    RightHandGenRecord rec = finalImageRecordMap.get(s.getId());
                    String finalImageUrl =
                            (Objects.nonNull(rec) && StrUtil.isNotBlank(rec.getFileUrl())) ? rec.getFileUrl() : null;
                    RightHandGenRecord videoRec = finalVideoRecordMap.get(s.getId());
                    String finalVideoUrl = (Objects.nonNull(videoRec) && StrUtil.isNotBlank(videoRec.getFileUrl()))
                            ? videoRec.getFileUrl()
                            : null;
                    RightHandGenRecord composeRec = finalComposeVideoRecordMap.get(s.getId());
                    String finalComposeVideoUrl =
                            (Objects.nonNull(composeRec) && StrUtil.isNotBlank(composeRec.getFileUrl()))
                                    ? composeRec.getFileUrl()
                                    : null;
                    return buildStoryboardVO(
                            s, finalImageUrl, parseReferenceImages(rec), finalVideoUrl, finalComposeVideoUrl);
                })
                .collect(Collectors.toList());
        fillVoiceoverInfo(list, vos, userId);
        return vos;
    }

    private void fillVoiceoverInfo(List<RightHandStoryboard> storyboards, List<StoryboardVO> vos, Long userId) {
        if (CollectionUtil.isEmpty(storyboards) || CollectionUtil.isEmpty(vos)) {
            return;
        }
        Map<Long, StoryboardVO> voById = new HashMap<>();
        for (StoryboardVO vo : vos) {
            if (Objects.nonNull(vo) && Objects.nonNull(vo.getId())) {
                voById.put(vo.getId(), vo);
            }
        }

        Map<Long, String> voiceTypeBySb = new HashMap<>();
        Map<Long, List<String>> rolesBySb = new HashMap<>();
        Set<String> allRoleKeys = new LinkedHashSet<>();
        for (RightHandStoryboard sb : storyboards) {
            List<DialogueSegment> segments = audioReferenceResolver.parse(sb.getDialogueText());
            if (CollectionUtil.isEmpty(segments)) {
                continue;
            }
            boolean hasNarration = false;
            boolean hasDialogue = false;
            LinkedHashSet<String> roles = new LinkedHashSet<>();
            for (DialogueSegment segment : segments) {
                if (segment.isNarration()) {
                    hasNarration = true;
                    continue;
                }
                hasDialogue = true;
                if (StrUtil.isNotBlank(segment.getRoleName())) {
                    String roleName = segment.getRoleName().trim();
                    roles.add(roleName);
                    allRoleKeys.add(StoryboardImageReferenceResolver.normalizeAssetRefName(roleName));
                    if (StrUtil.isNotBlank(segment.getRoleRef())) {
                        allRoleKeys.add(StoryboardImageReferenceResolver.normalizeAssetRefName(segment.getRoleRef()));
                    }
                }
            }
            if (hasNarration && hasDialogue) {
                voiceTypeBySb.put(sb.getId(), VOICE_TYPE_MIXED);
            } else if (hasDialogue) {
                voiceTypeBySb.put(sb.getId(), VOICE_TYPE_DIALOGUE);
            } else if (hasNarration) {
                voiceTypeBySb.put(sb.getId(), VOICE_TYPE_NARRATION);
            }
            if (!roles.isEmpty()) {
                rolesBySb.put(sb.getId(), new ArrayList<>(roles));
            }
        }

        Map<String, RightHandRolePropScene> assetByKey =
                loadCharacterAssetsForVoiceover(storyboards.get(0).getProjectId(), userId, allRoleKeys);

        Set<Long> assetIds = assetByKey.values().stream()
                .map(RightHandRolePropScene::getId)
                .filter(Objects::nonNull)
                .collect(Collectors.toCollection(LinkedHashSet::new));
        Long episodeId = storyboards.get(0).getEpisodeId();
        Map<Long, RightHandRoleVoiceBinding> bindingByAssetId = loadEnabledVoiceBindings(assetIds, episodeId, userId);

        Map<Long, String> audioStatusBySb = resolveAudioStatusBatch(storyboards, userId);

        for (RightHandStoryboard sb : storyboards) {
            StoryboardVO vo = voById.get(sb.getId());
            if (Objects.isNull(vo)) {
                continue;
            }
            vo.setVoiceType(voiceTypeBySb.get(sb.getId()));
            List<String> roles = rolesBySb.get(sb.getId());
            vo.setSpeakerRoles(roles);
            vo.setSpeakerVoices(buildSpeakerVoices(roles, assetByKey, bindingByAssetId));
            vo.setAudioStatus(audioStatusBySb.getOrDefault(sb.getId(), AUDIO_STATUS_NONE));
        }
    }

    private Map<String, RightHandRolePropScene> loadCharacterAssetsForVoiceover(
            Long projectId, Long userId, Set<String> neededKeys) {
        Map<String, RightHandRolePropScene> byKey = new HashMap<>();
        if (Objects.isNull(projectId) || Objects.isNull(userId) || CollectionUtil.isEmpty(neededKeys)) {
            return byKey;
        }
        List<RightHandRolePropScene> assets =
                rightHandRolePropSceneService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                        .select(RightHandRolePropScene::getId, RightHandRolePropScene::getName)
                        .eq(RightHandRolePropScene::getProjectId, projectId)
                        .eq(RightHandRolePropScene::getUserId, userId)
                        .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                        .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(assets)) {
            return byKey;
        }
        for (RightHandRolePropScene asset : assets) {
            if (StrUtil.isBlank(asset.getName())) {
                continue;
            }
            byKey.putIfAbsent(StoryboardImageReferenceResolver.normalizeAssetRefName(asset.getName()), asset);
        }
        return byKey;
    }

    private Map<Long, RightHandRoleVoiceBinding> loadEnabledVoiceBindings(
            Set<Long> assetIds, Long episodeId, Long userId) {
        Map<Long, RightHandRoleVoiceBinding> byAssetId = new HashMap<>();
        if (CollectionUtil.isEmpty(assetIds) || Objects.isNull(userId)) {
            return byAssetId;
        }
        List<RightHandRoleVoiceBinding> bindings =
                roleVoiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .select(
                                RightHandRoleVoiceBinding::getAssetId,
                                RightHandRoleVoiceBinding::getEpisodeId,
                                RightHandRoleVoiceBinding::getVoiceLibraryId,
                                RightHandRoleVoiceBinding::getVoiceCode,
                                RightHandRoleVoiceBinding::getVoiceName)
                        .in(RightHandRoleVoiceBinding::getAssetId, assetIds)
                        .and(
                                Objects.nonNull(episodeId),
                                w -> w.eq(RightHandRoleVoiceBinding::getEpisodeId, episodeId)
                                        .or()
                                        .isNull(RightHandRoleVoiceBinding::getEpisodeId)
                                        .or()
                                        .eq(RightHandRoleVoiceBinding::getEpisodeId, 0L))
                        .eq(RightHandRoleVoiceBinding::getUserId, userId)
                        .eq(RightHandRoleVoiceBinding::getStatus, STATUS_NORMAL)
                        .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(bindings)) {
            return byAssetId;
        }
        for (RightHandRoleVoiceBinding binding : bindings) {
            if (Objects.isNull(binding.getAssetId()) || Objects.isNull(binding.getVoiceLibraryId())) {
                continue;
            }
            RightHandRoleVoiceBinding existing = byAssetId.get(binding.getAssetId());
            if (Objects.isNull(existing)) {
                byAssetId.put(binding.getAssetId(), binding);
                continue;
            }
            boolean candidateExact = Objects.nonNull(episodeId) && Objects.equals(binding.getEpisodeId(), episodeId);
            boolean existingExact = Objects.nonNull(episodeId) && Objects.equals(existing.getEpisodeId(), episodeId);
            if (candidateExact && !existingExact) {
                byAssetId.put(binding.getAssetId(), binding);
            }
        }
        return byAssetId;
    }

    private List<StoryboardSpeakerVoiceVO> buildSpeakerVoices(
            List<String> roles,
            Map<String, RightHandRolePropScene> assetByKey,
            Map<Long, RightHandRoleVoiceBinding> bindingByAssetId) {
        if (CollectionUtil.isEmpty(roles)) {
            return null;
        }
        List<StoryboardSpeakerVoiceVO> result = new ArrayList<>(roles.size());
        for (String roleName : roles) {
            RightHandRolePropScene asset =
                    assetByKey.get(StoryboardImageReferenceResolver.normalizeAssetRefName(roleName));
            if (Objects.isNull(asset)) {
                result.add(StoryboardSpeakerVoiceVO.builder()
                        .roleName(roleName)
                        .voiceBound(false)
                        .build());
                continue;
            }
            RightHandRoleVoiceBinding binding = bindingByAssetId.get(asset.getId());
            if (Objects.isNull(binding)) {
                result.add(StoryboardSpeakerVoiceVO.builder()
                        .roleName(roleName)
                        .assetId(asset.getId())
                        .voiceBound(false)
                        .build());
                continue;
            }
            result.add(StoryboardSpeakerVoiceVO.builder()
                    .roleName(roleName)
                    .assetId(asset.getId())
                    .voiceBound(true)
                    .voiceLibraryId(binding.getVoiceLibraryId())
                    .voiceCode(binding.getVoiceCode())
                    .voiceName(binding.getVoiceName())
                    .build());
        }
        return result;
    }

    private Map<Long, String> resolveAudioStatusBatch(List<RightHandStoryboard> storyboards, Long userId) {
        Map<Long, String> statusBySb = new HashMap<>();
        if (CollectionUtil.isEmpty(storyboards)) {
            return statusBySb;
        }
        Set<Long> finalAudioIds = new LinkedHashSet<>();
        List<Long> needProcessingCheck = new ArrayList<>();
        for (RightHandStoryboard sb : storyboards) {
            if (Objects.nonNull(sb.getFinalAudioId())) {
                finalAudioIds.add(sb.getFinalAudioId());
            } else {
                needProcessingCheck.add(sb.getId());
            }
        }
        Map<Long, RightHandAudioRecord> audioById = new HashMap<>();
        if (CollectionUtil.isNotEmpty(finalAudioIds)) {
            List<RightHandAudioRecord> records =
                    rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                            .select(RightHandAudioRecord::getId, RightHandAudioRecord::getStatus)
                            .in(RightHandAudioRecord::getId, finalAudioIds)
                            .eq(RightHandAudioRecord::getUserId, userId)
                            .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
            if (CollectionUtil.isNotEmpty(records)) {
                for (RightHandAudioRecord r : records) {
                    audioById.put(r.getId(), r);
                }
            }
        }
        for (RightHandStoryboard sb : storyboards) {
            if (Objects.isNull(sb.getFinalAudioId())) {
                continue;
            }
            RightHandAudioRecord rec = audioById.get(sb.getFinalAudioId());
            if (Objects.isNull(rec) || StrUtil.isBlank(rec.getStatus())) {
                statusBySb.put(sb.getId(), AUDIO_STATUS_NONE);
            } else {
                statusBySb.put(sb.getId(), rec.getStatus());
            }
        }
        if (CollectionUtil.isNotEmpty(needProcessingCheck)) {
            List<RightHandAudioRecord> processing =
                    rightHandAudioRecordService.list(Wrappers.<RightHandAudioRecord>lambdaQuery()
                            .select(RightHandAudioRecord::getStoryboardId)
                            .in(RightHandAudioRecord::getStoryboardId, needProcessingCheck)
                            .eq(RightHandAudioRecord::getUserId, userId)
                            .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                            .eq(RightHandAudioRecord::getStatus, MediaTaskStatus.PROCESSING.name()));
            Set<Long> processingSbIds = CollectionUtil.isEmpty(processing)
                    ? Collections.emptySet()
                    : processing.stream()
                            .map(RightHandAudioRecord::getStoryboardId)
                            .filter(Objects::nonNull)
                            .collect(Collectors.toSet());
            for (Long sbId : needProcessingCheck) {
                statusBySb.put(
                        sbId, processingSbIds.contains(sbId) ? MediaTaskStatus.PROCESSING.name() : AUDIO_STATUS_NONE);
            }
        }
        return statusBySb;
    }

    private Map<Long, RightHandGenRecord> loadFinalImageRecordsByStoryboardIds(List<Long> storyboardIds, Long userId) {
        if (cn.hutool.core.collection.CollectionUtil.isEmpty(storyboardIds)) {
            return java.util.Collections.emptyMap();
        }
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandGenRecord::getStoryboardId,
                RightHandGenRecord::getFileUrl,
                RightHandGenRecord::getId,
                RightHandGenRecord::getGenParams);
        wrapper.in(RightHandGenRecord::getStoryboardId, storyboardIds);
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
        wrapper.in(RightHandGenRecord::getGenType, IMAGE_GEN_TYPES);
        wrapper.orderByDesc(RightHandGenRecord::getId);
        List<RightHandGenRecord> selectedImages = rightHandGenRecordService.list(wrapper);
        Map<Long, RightHandGenRecord> map = new java.util.HashMap<>();
        for (RightHandGenRecord r : selectedImages) {
            if (StrUtil.isNotBlank(r.getFileUrl())) {
                map.putIfAbsent(r.getStoryboardId(), r);
            }
        }
        return map;
    }

    private Map<Long, RightHandGenRecord> loadFinalVideoRecordsByStoryboards(
            List<RightHandStoryboard> storyboards, Long userId) {
        if (cn.hutool.core.collection.CollectionUtil.isEmpty(storyboards)) {
            return java.util.Collections.emptyMap();
        }
        Set<Long> finalVideoIds = new LinkedHashSet<>();
        for (RightHandStoryboard sb : storyboards) {
            if (Objects.nonNull(sb.getFinalVideoId())) {
                finalVideoIds.add(sb.getFinalVideoId());
            }
        }
        if (finalVideoIds.isEmpty()) {
            return java.util.Collections.emptyMap();
        }
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandGenRecord::getStoryboardId,
                RightHandGenRecord::getFileUrl,
                RightHandGenRecord::getId,
                RightHandGenRecord::getGenType);
        wrapper.in(RightHandGenRecord::getId, finalVideoIds);
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.in(RightHandGenRecord::getGenType, ORIGINAL_VIDEO_GEN_TYPES);
        List<RightHandGenRecord> records = rightHandGenRecordService.list(wrapper);
        Map<Long, RightHandGenRecord> recordById = new java.util.HashMap<>();
        for (RightHandGenRecord r : records) {
            if (StrUtil.isNotBlank(r.getFileUrl())) {
                recordById.put(r.getId(), r);
            }
        }
        Map<Long, RightHandGenRecord> map = new java.util.HashMap<>();
        for (RightHandStoryboard sb : storyboards) {
            RightHandGenRecord record =
                    Objects.isNull(sb.getFinalVideoId()) ? null : recordById.get(sb.getFinalVideoId());
            if (Objects.nonNull(record)) {
                map.put(sb.getId(), record);
            }
        }
        return map;
    }

    private Map<Long, RightHandGenRecord> loadFinalComposeVideoRecordsByStoryboardIds(
            List<Long> storyboardIds, Long userId) {
        if (cn.hutool.core.collection.CollectionUtil.isEmpty(storyboardIds)) {
            return java.util.Collections.emptyMap();
        }
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandGenRecord::getStoryboardId, RightHandGenRecord::getFileUrl, RightHandGenRecord::getId);
        wrapper.in(RightHandGenRecord::getStoryboardId, storyboardIds);
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
        wrapper.in(RightHandGenRecord::getGenType, COMPOSE_VIDEO_GEN_TYPES);
        wrapper.orderByDesc(RightHandGenRecord::getId);
        List<RightHandGenRecord> selectedComposeVideos = rightHandGenRecordService.list(wrapper);
        Map<Long, RightHandGenRecord> map = new java.util.HashMap<>();
        for (RightHandGenRecord r : selectedComposeVideos) {
            if (StrUtil.isNotBlank(r.getFileUrl())) {
                map.putIfAbsent(r.getStoryboardId(), r);
            }
        }
        return map;
    }

    private RightHandGenRecord resolveFinalComposeVideoRecord(Long storyboardId, Long userId) {
        if (Objects.isNull(storyboardId) || Objects.isNull(userId)) {
            return null;
        }
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandGenRecord::getFileUrl, RightHandGenRecord::getId);
        wrapper.eq(RightHandGenRecord::getStoryboardId, storyboardId);
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
        wrapper.in(RightHandGenRecord::getGenType, COMPOSE_VIDEO_GEN_TYPES);
        wrapper.orderByDesc(RightHandGenRecord::getId);
        wrapper.last("LIMIT 1");
        return rightHandGenRecordService.list(wrapper).stream().findFirst().orElse(null);
    }

    private List<StoryboardRefImageVO> parseReferenceImages(RightHandGenRecord record) {
        if (Objects.isNull(record) || StrUtil.isBlank(record.getGenParams())) {
            return null;
        }
        try {
            com.alibaba.fastjson2.JSONObject root = JSON.parseObject(record.getGenParams());
            if (Objects.isNull(root)) {
                return null;
            }
            com.alibaba.fastjson2.JSONArray manifest = root.getJSONArray("referenceManifest");
            if (CollectionUtil.isEmpty(manifest)) {
                return null;
            }
            List<StoryboardRefImageVO> result = new java.util.ArrayList<>();
            for (int i = 0; i < manifest.size(); i++) {
                com.alibaba.fastjson2.JSONObject ref = manifest.getJSONObject(i);
                if (Objects.isNull(ref)) {
                    continue;
                }
                result.add(StoryboardRefImageVO.builder()
                        .n(ref.getInteger("n"))
                        .name(ref.getString("name"))
                        .assetKind(ref.getString("assetKind"))
                        .assetName(ref.getString("assetName"))
                        .url(ref.getString("url"))
                        .type(ref.getString("type"))
                        .build());
            }
            return result.isEmpty() ? null : result;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.1",
                    record.getId(),
                    e.getMessage()));
            return null;
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public StoryboardVO createStoryboard(StoryboardCreateRequest request, Long userId) {
        Long episodeId = validateProjectAndEpisode(request.getProjectId(), request.getEpisodeId(), userId);

        creationStepService.checkStepUnlocked(
                request.getProjectId(), episodeId, userId, CreationStepEnum.STORYBOARD.getValue());

        RightHandStoryboard sourceStoryboard = null;
        if (Objects.nonNull(request.getSourceStoryboardId())) {
            sourceStoryboard = getStoryboardWithOwnerCheck(request.getSourceStoryboardId(), userId);
            boolean sameScope = Objects.equals(sourceStoryboard.getProjectId(), request.getProjectId())
                    && Objects.equals(sourceStoryboard.getEpisodeId(), episodeId);
            if (!sameScope) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.2",
                        sourceStoryboard.getId(),
                        request.getProjectId(),
                        episodeId));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.1"));
            }
        }

        Long insertAfterSort = request.getInsertAfterSort();
        long nextSort;
        boolean insertedAtPosition = Objects.nonNull(insertAfterSort) && insertAfterSort >= 0;

        if (insertedAtPosition) {
            LambdaUpdateWrapper<RightHandStoryboard> shiftWrapper = Wrappers.lambdaUpdate();
            shiftWrapper.eq(RightHandStoryboard::getProjectId, request.getProjectId());
            shiftWrapper.eq(RightHandStoryboard::getEpisodeId, episodeId);
            shiftWrapper.eq(RightHandStoryboard::getUserId, userId);
            shiftWrapper.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
            shiftWrapper.gt(RightHandStoryboard::getSortOrder, insertAfterSort);
            shiftWrapper.setSql("sort_order = sort_order + 1");
            shiftWrapper.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
            shiftWrapper.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
            rightHandStoryboardService.update(shiftWrapper);
            nextSort = insertAfterSort + 1;
        } else {
            LambdaQueryWrapper<RightHandStoryboard> maxWrapper = Wrappers.lambdaQuery();
            maxWrapper.eq(RightHandStoryboard::getProjectId, request.getProjectId());
            maxWrapper.eq(RightHandStoryboard::getUserId, userId);
            maxWrapper.eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL);
            maxWrapper.eq(RightHandStoryboard::getEpisodeId, episodeId);
            maxWrapper.orderByDesc(RightHandStoryboard::getSortOrder);
            maxWrapper.last("LIMIT 1");
            RightHandStoryboard last = rightHandStoryboardService.list(maxWrapper).stream()
                    .findFirst()
                    .orElse(null);
            nextSort = (last != null && last.getSortOrder() != null) ? last.getSortOrder() + 1 : 1;
        }

        RightHandStoryboard storyboard = new RightHandStoryboard();
        storyboard.setProjectId(request.getProjectId());
        storyboard.setEpisodeId(episodeId);
        storyboard.setUserId(userId);
        storyboard.setSortOrder(nextSort);
        if (Objects.nonNull(sourceStoryboard)) {
            copyStoryboardContent(sourceStoryboard, storyboard);
        }
        storyboard.setScriptParams(synchronizeScriptParamsShotNumber(storyboard.getScriptParams(), nextSort));
        storyboard.setTitle(
                StrUtil.isNotBlank(request.getTitle()) ? request.getTitle() : buildDefaultStoryboardTitle(nextSort));
        storyboard.setDelFlag(DEL_FLAG_NORMAL);
        storyboard.setCreateBy(String.valueOf(userId));
        storyboard.setCreateTime(DateUtils.getNowDate());
        if (!rightHandStoryboardService.save(storyboard)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.3",
                    request.getProjectId(),
                    episodeId));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.2"));
        }
        if (Objects.nonNull(sourceStoryboard)) {
            cloneStoryboardMediaRecords(sourceStoryboard, storyboard, userId);
        }
        if (insertedAtPosition) {
            synchronizeStoryboardNumberFieldsByScope(request.getProjectId(), episodeId, userId);
        }
        if (Objects.nonNull(sourceStoryboard)) {
            return buildStoryboardVO(storyboard);
        }
        return buildStoryboardVO(storyboard, null);
    }

    private void copyStoryboardContent(RightHandStoryboard source, RightHandStoryboard target) {
        target.setStoryScript(source.getStoryScript());
        target.setDialogueText(source.getDialogueText());
        target.setScriptParams(source.getScriptParams());
        target.setImagePrompt(source.getImagePrompt());
        target.setScriptImageReferences(source.getScriptImageReferences());
        target.setImagePromptReferences(source.getImagePromptReferences());
        target.setImagePromptRaw(source.getImagePromptRaw());
        target.setGridType(source.getGridType());
        target.setVideoPrompt(source.getVideoPrompt());
        target.setVideoPromptImage(source.getVideoPromptImage());
    }

    private void cloneStoryboardMediaRecords(RightHandStoryboard source, RightHandStoryboard target, Long userId) {
        List<String> copyableGenTypes = new ArrayList<>(IMAGE_GEN_TYPES);
        copyableGenTypes.addAll(ORIGINAL_VIDEO_GEN_TYPES);
        List<RightHandGenRecord> sourceRecords =
                rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .eq(RightHandGenRecord::getStoryboardId, source.getId())
                        .eq(RightHandGenRecord::getUserId, userId)
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandGenRecord::getStatus, GEN_STATUS_SUCCESS)
                        .in(RightHandGenRecord::getGenType, copyableGenTypes)
                        .orderByAsc(RightHandGenRecord::getId));
        if (CollectionUtil.isEmpty(sourceRecords)) {
            return;
        }

        Date now = DateUtils.getNowDate();
        String operator = String.valueOf(userId);
        Map<Long, Long> clonedIdBySourceId = new LinkedHashMap<>();
        Map<Long, RightHandGenRecord> clonedRecordBySourceId = new LinkedHashMap<>();
        for (RightHandGenRecord sourceRecord : sourceRecords) {
            RightHandGenRecord cloned = copyStoryboardMediaRecord(sourceRecord, target, now, operator);
            if (!rightHandGenRecordService.save(cloned) || Objects.isNull(cloned.getId())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.4",
                        source.getId(),
                        sourceRecord.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.3"));
            }
            clonedIdBySourceId.put(sourceRecord.getId(), cloned.getId());
            clonedRecordBySourceId.put(sourceRecord.getId(), cloned);
        }

        for (RightHandGenRecord sourceRecord : sourceRecords) {
            RightHandGenRecord cloned = clonedRecordBySourceId.get(sourceRecord.getId());
            cloned.setBaseImageId(clonedIdBySourceId.get(sourceRecord.getBaseImageId()));
            cloned.setFirstImageId(clonedIdBySourceId.get(sourceRecord.getFirstImageId()));
            cloned.setLastImageId(clonedIdBySourceId.get(sourceRecord.getLastImageId()));
            if (Objects.nonNull(cloned.getBaseImageId())
                    || Objects.nonNull(cloned.getFirstImageId())
                    || Objects.nonNull(cloned.getLastImageId())) {
                cloned.setUpdateTime(now);
                cloned.setUpdateBy(operator);
                if (!rightHandGenRecordService.updateById(cloned)) {
                    log.error(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.5",
                            sourceRecord.getId(),
                            cloned.getId()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.3"));
                }
            }
        }

        target.setFinalImageId(clonedIdBySourceId.get(source.getFinalImageId()));
        target.setFinalVideoId(clonedIdBySourceId.get(source.getFinalVideoId()));
        target.setFinalAudioId(null);
        target.setUpdateTime(now);
        target.setUpdateBy(operator);
        if (!rightHandStoryboardService.updateById(target)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.6",
                    source.getId(),
                    target.getId()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.3"));
        }
    }

    private RightHandGenRecord copyStoryboardMediaRecord(
            RightHandGenRecord source, RightHandStoryboard target, Date now, String operator) {
        RightHandGenRecord cloned = new RightHandGenRecord();
        cloned.setUserId(target.getUserId());
        cloned.setProjectId(target.getProjectId());
        cloned.setEpisodeId(target.getEpisodeId());
        cloned.setStoryboardId(target.getId());
        cloned.setGenType(source.getGenType());
        cloned.setFileUrl(source.getFileUrl());
        cloned.setStatus(GEN_STATUS_SUCCESS);
        cloned.setGenParams(source.getGenParams());
        cloned.setModelId(source.getModelId());
        cloned.setPromptText(source.getPromptText());
        cloned.setUserInputText(source.getUserInputText());
        cloned.setVideoDuration(source.getVideoDuration());
        cloned.setSoundDesc(source.getSoundDesc());
        cloned.setCostCredits(BigDecimal.ZERO);
        cloned.setIsSelected(source.getIsSelected());
        cloned.setDelFlag(DEL_FLAG_NORMAL);
        cloned.setCreateTime(now);
        cloned.setCreateBy(operator);
        cloned.setUpdateTime(now);
        cloned.setUpdateBy(operator);
        return cloned;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public int deleteStoryboard(StoryboardDeleteRequest request, Long userId) {
        List<Long> ids =
                request.getIds().stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (CollectionUtil.isEmpty(ids)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.7",
                    request.getIds(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.rps.assembler.storyboard_video_prompt_continuity_assembler.1"));
        }
        if (ids.size() > MAX_BATCH_DELETE) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.8",
                    ids.size(),
                    MAX_BATCH_DELETE,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.4"));
        }
        List<RightHandStoryboard> list = rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                .select(RightHandStoryboard::getId, RightHandStoryboard::getUserId)
                .in(RightHandStoryboard::getId, ids)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        if (list.size() != ids.size()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.9",
                    ids.size(),
                    list.size(),
                    ids,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        boolean allOwned = list.stream().allMatch(s -> Objects.equals(s.getUserId(), userId));
        if (!allOwned) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.10", ids, userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        generationArtifactCleanupService.cleanupByStoryboardIds(ids);
        int affected = rightHandStoryboardService
                .getBaseMapper()
                .delete(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .in(RightHandStoryboard::getId, ids)
                        .eq(RightHandStoryboard::getUserId, userId));
        if (affected != ids.size()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.11",
                    affected,
                    ids.size(),
                    ids,
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.6"));
        }
        return affected;
    }

    private static final int MAX_BATCH_SORT = 5000;

    private static final int SORT_UPDATE_BATCH_SIZE = 200;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void sortStoryboards(StoryboardSortRequest request, Long userId) {
        List<Long> sortedIds = request.getSortedIds();
        if (CollectionUtil.isEmpty(sortedIds)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.12", userId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        if (sortedIds.size() > MAX_BATCH_SORT) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.13",
                    sortedIds.size(),
                    MAX_BATCH_SORT));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.5"));
        }
        List<Long> distinctIds =
                sortedIds.stream().filter(Objects::nonNull).distinct().collect(Collectors.toList());
        if (distinctIds.size() != sortedIds.size()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.14",
                    sortedIds.size(),
                    distinctIds.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId)
                        .in(RightHandStoryboard::getId, sortedIds)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        if (storyboards.size() != distinctIds.size()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.15",
                    distinctIds.size(),
                    storyboards.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        long scopeCount = storyboards.stream()
                .map(s -> s.getProjectId() + ":" + s.getEpisodeId())
                .distinct()
                .count();
        if (scopeCount > 1) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.16", scopeCount));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.core_compose_service_impl.2"));
        }
        RightHandStoryboard scope = storyboards.get(0);
        long activeCount = rightHandStoryboardService.count(Wrappers.<RightHandStoryboard>lambdaQuery()
                .eq(RightHandStoryboard::getProjectId, scope.getProjectId())
                .eq(RightHandStoryboard::getEpisodeId, scope.getEpisodeId())
                .eq(RightHandStoryboard::getUserId, userId)
                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        if (activeCount != sortedIds.size()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.17",
                    scope.getProjectId(),
                    scope.getEpisodeId(),
                    activeCount,
                    sortedIds.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.6"));
        }
        Date updateTime = DateUtils.getNowDate();
        List<RightHandStoryboard> sortUpdates = new ArrayList<>(sortedIds.size());
        for (int i = 0; i < sortedIds.size(); i++) {
            RightHandStoryboard update = new RightHandStoryboard();
            update.setId(sortedIds.get(i));
            update.setSortOrder((long) (i + 1));
            update.setUpdateBy(String.valueOf(userId));
            update.setUpdateTime(updateTime);
            sortUpdates.add(update);
        }
        if (!rightHandStoryboardService.updateBatchById(sortUpdates, SORT_UPDATE_BATCH_SIZE)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.18",
                    scope.getProjectId(),
                    scope.getEpisodeId(),
                    sortedIds.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.7"));
        }
        synchronizeStoryboardNumberFieldsByIds(sortedIds, userId);
    }

    private void synchronizeStoryboardNumberFieldsByScope(Long projectId, Long episodeId, Long userId) {
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId, RightHandStoryboard::getTitle,
                                RightHandStoryboard::getSortOrder, RightHandStoryboard::getScriptParams)
                        .eq(RightHandStoryboard::getProjectId, projectId)
                        .eq(RightHandStoryboard::getEpisodeId, episodeId)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        synchronizeStoryboardNumberFields(storyboards, userId);
    }

    private void synchronizeStoryboardNumberFieldsByIds(List<Long> storyboardIds, Long userId) {
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return;
        }
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId, RightHandStoryboard::getTitle,
                                RightHandStoryboard::getSortOrder, RightHandStoryboard::getScriptParams)
                        .in(RightHandStoryboard::getId, storyboardIds)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        synchronizeStoryboardNumberFields(storyboards, userId);
    }

    private void synchronizeStoryboardNumberFields(List<RightHandStoryboard> storyboards, Long userId) {
        if (CollectionUtil.isEmpty(storyboards)) {
            return;
        }
        List<RightHandStoryboard> updates = new ArrayList<>();
        Date updateTime = DateUtils.getNowDate();
        for (RightHandStoryboard storyboard : storyboards) {
            if (Objects.isNull(storyboard.getId()) || Objects.isNull(storyboard.getSortOrder())) {
                continue;
            }
            String synchronizedParams =
                    synchronizeScriptParamsShotNumber(storyboard.getScriptParams(), storyboard.getSortOrder());
            String synchronizedTitle = isDefaultStoryboardTitle(storyboard.getTitle())
                    ? buildDefaultStoryboardTitle(storyboard.getSortOrder())
                    : storyboard.getTitle();
            boolean paramsChanged = !Objects.equals(storyboard.getScriptParams(), synchronizedParams);
            boolean titleChanged = !Objects.equals(storyboard.getTitle(), synchronizedTitle);
            if (!paramsChanged && !titleChanged) {
                continue;
            }
            RightHandStoryboard update = new RightHandStoryboard();
            update.setId(storyboard.getId());
            if (paramsChanged) {
                update.setScriptParams(synchronizedParams);
            }
            if (titleChanged) {
                update.setTitle(synchronizedTitle);
            }
            update.setUpdateBy(String.valueOf(userId));
            update.setUpdateTime(updateTime);
            updates.add(update);
        }
        if (CollectionUtil.isNotEmpty(updates)
                && !rightHandStoryboardService.updateBatchById(updates, SORT_UPDATE_BATCH_SIZE)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.19",
                    updates.size(),
                    userId));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.7"));
        }
    }

    private String synchronizeScriptParamsShotNumber(String scriptParams, Long sortOrder) {
        if (Objects.isNull(sortOrder)) {
            return scriptParams;
        }
        LinkedHashMap<String, Object> params = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(scriptParams)) {
            try {
                LinkedHashMap<String, Object> parsed = JSON.parseObject(
                        scriptParams, new com.alibaba.fastjson2.TypeReference<LinkedHashMap<String, Object>>() {});
                if (Objects.nonNull(parsed)) {
                    params.putAll(parsed);
                }
            } catch (Exception e) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.20",
                                sortOrder,
                                e.getMessage()),
                        e);
                throw new ServiceException(
                        Messages.get("error.application_core.rps.helper.storyboard_timeline_numbering.1"));
            }
        }
        String expectedShotNumber = formatGlobalShotNumber(sortOrder);
        Object currentShotNumber = params.get("镜号");
        if (Objects.nonNull(currentShotNumber)
                && Objects.equals(expectedShotNumber, StrUtil.trim(String.valueOf(currentShotNumber)))) {
            return scriptParams;
        }
        params.put("镜号", expectedShotNumber);
        return JSON.toJSONString(params);
    }

    private String formatGlobalShotNumber(Long sortOrder) {
        return String.format("%03d", sortOrder);
    }

    private String buildDefaultStoryboardTitle(Long sortOrder) {
        return "分镜脚本" + formatGlobalShotNumber(sortOrder);
    }

    private boolean isDefaultStoryboardTitle(String title) {
        String prefix = "分镜脚本";
        if (StrUtil.isBlank(title) || !title.startsWith(prefix)) {
            return false;
        }
        String suffix = title.substring(prefix.length());
        return StrUtil.isNotBlank(suffix) && suffix.chars().allMatch(Character::isDigit);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void saveStoryboard(StoryboardSaveRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getId(), userId);
        creationStepService.checkStepUnlocked(
                storyboard.getProjectId(), storyboard.getEpisodeId(), userId, CreationStepEnum.STORYBOARD.getValue());

        if (request.getTitle() != null) {
            storyboard.setTitle(request.getTitle());
        }
        boolean referencesChanged = false;
        if (request.getScriptImageReferences() != null) {
            var references = storyboardImageBindings.validate(storyboard, request.getScriptImageReferences());
            var previous = StoryboardImageBindings.read(storyboard.getScriptImageReferences());
            referencesChanged = !Objects.equals(references, previous == null ? List.of() : previous);
            storyboard.setScriptImageReferences(StoryboardImageBindings.write(references));
        }
        boolean scriptChanged = referencesChanged;
        if (request.getStoryScript() != null) {
            scriptChanged |= syncEditedStoryScript(storyboard, request.getStoryScript());
        }
        if (request.getDialogueText() != null) {
            storyboard.setDialogueText(request.getDialogueText());
        }
        if (request.getSortOrder() != null) {
            Long newSortOrder = Long.valueOf(request.getSortOrder());
            storyboard.setSortOrder(newSortOrder);
            storyboard.setScriptParams(synchronizeScriptParamsShotNumber(storyboard.getScriptParams(), newSortOrder));
            if (isDefaultStoryboardTitle(storyboard.getTitle())) {
                storyboard.setTitle(buildDefaultStoryboardTitle(newSortOrder));
            }
        }

        storyboard.setUpdateTime(DateUtils.getNowDate());
        storyboard.setUpdateBy(String.valueOf(userId));
        rightHandStoryboardService.updateById(storyboard);

        if (scriptChanged) {
            LambdaUpdateWrapper<RightHandStoryboard> clear = Wrappers.lambdaUpdate();
            clear.eq(RightHandStoryboard::getId, storyboard.getId());
            clear.set(RightHandStoryboard::getImagePrompt, null);
            clear.set(RightHandStoryboard::getImagePromptRaw, null);
            clear.set(RightHandStoryboard::getImagePromptReferences, null);
            clear.set(RightHandStoryboard::getGridType, null);
            clear.set(RightHandStoryboard::getVideoPrompt, null);
            clear.set(RightHandStoryboard::getVideoPromptImage, null);
            clear.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
            clear.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
            rightHandStoryboardService.update(clear);
        }
    }

    private boolean syncEditedStoryScript(RightHandStoryboard storyboard, String editedReadable) {
        LinkedHashMap<String, Object> params = parseScriptParamsOrdered(storyboard.getScriptParams());
        LinkedHashMap<String, String> edited = parseReadableToFields(editedReadable);
        if (edited.isEmpty()) {
            boolean changed = !Objects.equals(storyboard.getStoryScript(), editedReadable);
            if (changed) {
                params.put("用户编辑正文", editedReadable);
                storyboard.setScriptParams(JSON.toJSONString(params));
            }
            storyboard.setStoryScript(editedReadable);
            return changed;
        }
        edited.keySet().removeAll(SHOT_META_SKIP_KEYS);
        if (edited.isEmpty()) {
            storyboard.setStoryScript(renderShotReadable(params));
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.21",
                    storyboard.getId()));
            return false;
        }
        boolean changed = false;
        String changedKey = null;
        for (Map.Entry<String, String> e : edited.entrySet()) {
            Object oldVal = params.get(e.getKey());
            String oldStr = normalizeScriptFieldValue(oldVal);
            String newStr = normalizeScriptFieldValue(e.getValue());
            if (!Objects.equals(oldStr, newStr)) {
                changed = true;
                changedKey = e.getKey();
                break;
            }
        }
        if (changed) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.22",
                    storyboard.getId(),
                    changedKey));
        }
        params.putAll(edited);
        if (Objects.nonNull(storyboard.getSortOrder())) {
            params.put("镜号", formatGlobalShotNumber(storyboard.getSortOrder()));
        }
        storyboard.setScriptParams(JSON.toJSONString(params));
        storyboard.setStoryScript(renderShotReadable(params));
        return changed;
    }

    private LinkedHashMap<String, Object> parseScriptParamsOrdered(String json) {
        if (StrUtil.isBlank(json)) {
            return new LinkedHashMap<>();
        }
        try {
            LinkedHashMap<String, Object> map =
                    JSON.parseObject(json, new com.alibaba.fastjson2.TypeReference<LinkedHashMap<String, Object>>() {});
            return map == null ? new LinkedHashMap<>() : map;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.23",
                    e.getMessage()));
            return new LinkedHashMap<>();
        }
    }

    private LinkedHashMap<String, String> parseReadableToFields(String text) {
        LinkedHashMap<String, String> out = new LinkedHashMap<>();
        if (StrUtil.isBlank(text)) {
            return out;
        }
        String currentKey = null;
        StringBuilder currentVal = new StringBuilder();
        for (String rawLine : text.split("\n", -1)) {
            String line = rawLine.replace("\r", "");
            String[] kv = matchLeadingKey(line);
            if (kv != null) {
                if (currentKey != null) {
                    out.put(currentKey, currentVal.toString().trim());
                }
                currentKey = kv[0];
                currentVal = new StringBuilder(kv[1]);
            } else if (currentKey != null) {
                currentVal.append('\n').append(line);
            }
        }
        if (currentKey != null) {
            out.put(currentKey, currentVal.toString().trim());
        }
        return out;
    }

    private String[] matchLeadingKey(String line) {
        if (StrUtil.isBlank(line)) {
            return null;
        }
        for (String key : SHOT_PARAM_KEYS) {
            if (line.startsWith(key + "：")) {
                return new String[] {key, line.substring(key.length() + 1)};
            }
            if (line.startsWith(key + ":")) {
                return new String[] {key, line.substring(key.length() + 1)};
            }
        }
        return null;
    }

    private String normalizeScriptFieldValue(Object value) {
        if (Objects.isNull(value)) {
            return "";
        }
        String text;
        if (value instanceof Map<?, ?> || value instanceof Collection<?>) {
            text = JSON.toJSONString(value);
        } else {
            text = String.valueOf(value);
        }
        if (StrUtil.isBlank(text)) {
            return "";
        }
        String normalized = text.replace("\r\n", "\n").replace('\r', '\n');
        String[] lines = normalized.split("\n", -1);
        int start = 0;
        int end = lines.length - 1;
        while (start <= end && StrUtil.isBlank(lines[start])) {
            start++;
        }
        while (end >= start && StrUtil.isBlank(lines[end])) {
            end--;
        }
        StringBuilder sb = new StringBuilder();
        for (int i = start; i <= end; i++) {
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(StrUtil.trim(lines[i]));
        }
        return sb.toString();
    }

    private String renderShotReadable(LinkedHashMap<String, Object> params) {
        StringBuilder sb = new StringBuilder();
        for (Map.Entry<String, Object> entry : params.entrySet()) {
            if (SHOT_META_SKIP_KEYS.contains(entry.getKey())) {
                continue;
            }
            String val = entry.getValue() == null ? "" : String.valueOf(entry.getValue());
            if (StrUtil.isBlank(val)) {
                continue;
            }
            if (sb.length() > 0) {
                sb.append('\n');
            }
            sb.append(entry.getKey()).append('：').append(val);
        }
        return sb.toString();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public GenRecordVO generateMedia(GenerateMediaRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);

        GenTypeEnum genTypeEnum = GenTypeEnum.getByValue(request.getGenType());
        if (Objects.isNull(genTypeEnum)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.24",
                    request.getGenType()));
            throw new ServiceException(
                    Messages.get("error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.8"));
        }

        boolean isImageType =
                Objects.equals(GenTypeEnum.IMAGE, genTypeEnum) || Objects.equals(GenTypeEnum.GRID, genTypeEnum);
        int requiredStep = isImageType ? CreationStepEnum.STORYBOARD.getValue() : CreationStepEnum.VIDEO.getValue();
        creationStepService.checkStepUnlocked(
                storyboard.getProjectId(), storyboard.getEpisodeId(), userId, requiredStep);

        RightHandAiModel model = getAvailableModel(request.getModelId());

        RightHandComicProject project = rightHandComicProjectService.getById(storyboard.getProjectId());
        if (project == null) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.25",
                    storyboard.getProjectId(),
                    storyboard.getId()));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.1"));
        }
        boolean isEconomyMode = "economy".equals(project.getDefaultGenMode());

        switch (genTypeEnum) {
            case IMAGE:
            case GRID:
                if (request.getGenParams() == null
                        || StringUtils.isEmpty(request.getGenParams().getImagePrompt())) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.26",
                            request.getStoryboardId()));
                    throw new ServiceException(
                            Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.1"));
                }
                break;
            case I2V:
                if (Objects.isNull(request.getBaseImageId())) {
                    log.error(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.27",
                            request.getStoryboardId()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.9"));
                }
                if (request.getGenParams() == null
                        || StringUtils.isEmpty(request.getGenParams().getVideoPrompt())) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.28",
                            request.getStoryboardId()));
                    throw new ServiceException(
                            Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.4"));
                }
                break;
            case MULTI:
                if (request.getGenParams() == null
                        || StringUtils.isEmpty(request.getGenParams().getVideoPrompt())) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.29",
                            request.getStoryboardId()));
                    throw new ServiceException(
                            Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.4"));
                }
                break;
            case EDGE:
                if (Objects.isNull(request.getFirstImageId()) || Objects.isNull(request.getLastImageId())) {
                    log.error(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.30",
                            request.getStoryboardId()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.10"));
                }
                if (request.getGenParams() == null
                        || StringUtils.isEmpty(request.getGenParams().getVideoPrompt())) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.31",
                            request.getStoryboardId()));
                    throw new ServiceException(
                            Messages.get("error.application_core.service.impl.media_generation_biz_service_impl.4"));
                }
                break;
            default:
                break;
        }

        validateGenParamsForProject(request.getGenParams(), isEconomyMode, isImageType);

        String assembledPrompt = assemblePrompt(request, genTypeEnum);

        List<String> referenceImages = fetchAllAssetUrlsFromRequest(request);

        BigDecimal costCredits = BillingConstants.normalizeAccountAmount(
                billingPriceMultiplierService.apply(model.getCostCredits(), model.getBillingMultiplier()));
        String videoAspectRatioCandidate = isImageType ? null : resolveVideoAspectRatioCandidate(request, project);
        String stableTraceId = buildStableBillingTraceId(userId, request, assembledPrompt, videoAspectRatioCandidate);

        if (costCredits != null && costCredits.compareTo(BigDecimal.ZERO) > 0) {
            String operation = isImageType ? "分镜图片生成" : "分镜视频生成";
            String bizName = project.getProjectName() + "：" + operation;
            accountUpdateService.freeze(
                    userId, costCredits, stableTraceId, BIZ_TYPE_CREATE, bizName, model.getModelCode());
        }

        boolean needCompensate = true;
        try {
            String genParamsJson = JSON.toJSONString(request.getGenParams());

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("prompt", assembledPrompt);
            payload.put("referenceImages", referenceImages);
            payload.put("genParams", request.getGenParams());
            payload.put("storyboardId", storyboard.getId());
            payload.put("userId", userId);
            String payloadJson = JSON.toJSONString(payload);

            RightHandGenRecord record = new RightHandGenRecord();
            record.setUserId(userId);
            record.setProjectId(storyboard.getProjectId());
            record.setEpisodeId(storyboard.getEpisodeId());
            record.setStoryboardId(request.getStoryboardId());
            record.setGenType(request.getGenType());
            record.setModelId(request.getModelId());
            record.setUserInputText(request.getUserInputText());
            record.setBaseImageId(request.getBaseImageId());
            record.setFirstImageId(request.getFirstImageId());
            record.setLastImageId(request.getLastImageId());
            record.setVideoDuration(
                    request.getVideoDuration() != null ? Long.valueOf(request.getVideoDuration()) : null);
            record.setSoundDesc(request.getSoundDesc());
            record.setCostCredits(costCredits);
            record.setIsSelected(SELECTED_NO);
            record.setPromptText(assembledPrompt);
            record.setGenParams(genParamsJson);
            record.setRemark(payloadJson);
            record.setDelFlag(DEL_FLAG_NORMAL);
            record.setCreateTime(DateUtils.getNowDate());

            MediaTaskResponse taskResponse;
            if (isImageType) {
                String finalPrompt = buildImageFinalPrompt(request, assembledPrompt);
                if (request.getGenParams() != null) {
                    payload.put("shotSize", request.getGenParams().getShotSize());
                    payload.put("cameraAngle", request.getGenParams().getCameraAngle());
                    payload.put("colorTone", request.getGenParams().getColorTone());
                    payload.put("focalLength", request.getGenParams().getFocalLength());
                    payload.put("lighting", request.getGenParams().getLighting());
                    payload.put("exposureBlur", request.getGenParams().getExposureBlur());
                }
                record.setRemark(JSON.toJSONString(payload));

                MediaImageGenerateRequest imageRequest = new MediaImageGenerateRequest();
                imageRequest.setPrompt(finalPrompt);
                if (!referenceImages.isEmpty()) {
                    imageRequest.setReferenceImageUrl(referenceImages.get(0));
                }
                Map<String, Object> options = new LinkedHashMap<>();
                options.put("referenceImages", referenceImages);
                options.put("payloadSnapshot", JSON.toJSONString(payload));
                imageRequest.setOptions(options);

                taskResponse = mediaGenerationService.generateImage(imageRequest);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.32",
                        taskResponse.getTaskId(),
                        taskResponse.getStatus()));
            } else {
                RightHandGenRecord baseImageRecord = null;
                String baseImageUrl = null;
                if (Objects.equals(GenTypeEnum.I2V, genTypeEnum) || Objects.equals(GenTypeEnum.EDGE, genTypeEnum)) {
                    Long baseId = Objects.equals(GenTypeEnum.I2V, genTypeEnum)
                            ? request.getBaseImageId()
                            : request.getFirstImageId();
                    baseImageRecord = rightHandGenRecordService.getById(baseId);
                    if (baseImageRecord == null) {
                        log.info(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.33",
                                baseId,
                                request.getStoryboardId()));
                        throw new ServiceException(Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.11"));
                    }
                    if (!Objects.equals(userId, baseImageRecord.getUserId())
                            || !Objects.equals(request.getStoryboardId(), baseImageRecord.getStoryboardId())) {
                        log.error(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.34",
                                baseId,
                                baseImageRecord.getUserId(),
                                userId,
                                baseImageRecord.getStoryboardId(),
                                request.getStoryboardId()));
                        throw new ServiceException(Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.11"));
                    }
                    if (StringUtils.isEmpty(baseImageRecord.getFileUrl())) {
                        log.info(Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.35",
                                baseId));
                        throw new ServiceException(Messages.get(
                                "error.application_core.service.impl.media_generation_biz_service_impl.3"));
                    }
                    baseImageUrl = baseImageRecord.getFileUrl();
                }
                String finalPrompt = buildVideoFinalPrompt(request, assembledPrompt);
                if (request.getGenParams() != null) {
                    payload.put("cameraMovement", request.getGenParams().getCameraMovement());
                    payload.put("shootingTechnique", request.getGenParams().getShootingTechnique());
                }
                payload.put("baseImageUrl", baseImageUrl);
                record.setRemark(JSON.toJSONString(payload));

                MediaVideoGenerateRequest videoRequest = new MediaVideoGenerateRequest();
                videoRequest.setPrompt(finalPrompt);
                videoRequest.setImageUrl(baseImageUrl);
                if (request.getVideoDuration() != null) {
                    videoRequest.setDurationSeconds(request.getVideoDuration());
                }
                Map<String, Object> options = new LinkedHashMap<>();
                options.put("referenceImages", referenceImages);
                options.put("payloadSnapshot", JSON.toJSONString(payload));
                videoRequest.setOptions(options);

                AgentModelDefault videoAgentModel =
                        agentModelResolver.resolveDefault(storyboard.getProjectId(), AgentScene.STORYBOARD_VIDEO);
                if (StringUtils.isEmpty(videoRequest.getModelName())) {
                    videoRequest.setModelName(videoAgentModel.getModelCode());
                }
                AiModelConfigVo videoModelConfig =
                        aiModelConfigService.selectByModelCode(videoAgentModel.getModelCode());
                videoRequest.setAspectRatio(resolveVideoAspectRatio(request, project, videoModelConfig));
                agentDefaultParamsApplier.applyToVideo(videoAgentModel, videoRequest, videoModelConfig);

                payload.put("aspectRatio", videoRequest.getAspectRatio());
                record.setRemark(JSON.toJSONString(payload));
                options.put("payloadSnapshot", JSON.toJSONString(payload));

                taskResponse = mediaGenerationService.generateVideo(videoRequest);
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.36",
                        taskResponse.getTaskId(),
                        taskResponse.getStatus()));
            }

            if (taskResponse.getTaskId() != null) {
                record.setTaskId(taskResponse.getTaskId().toString());
            }
            if (MediaTaskStatus.SUCCEEDED.name().equals(taskResponse.getStatus())) {
                if (StringUtils.isEmpty(taskResponse.getOssUrl())) {
                    log.error(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.37",
                            taskResponse.getTaskId(),
                            taskResponse.getOriginUrl()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.6"));
                }
                record.setFileUrl(taskResponse.getOssUrl());
                record.setStatus(1);
            } else if (MediaTaskStatus.FAILED.name().equals(taskResponse.getStatus())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.38",
                        taskResponse.getTaskId(),
                        taskResponse.getErrorMessage()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.12"));
            } else {
                record.setStatus(0);
            }
            rightHandGenRecordService.save(record);

            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.39",
                    record.getId(),
                    request.getStoryboardId(),
                    userId,
                    record.getStatus()));

            if (costCredits != null && costCredits.compareTo(BigDecimal.ZERO) > 0) {
                accountUpdateService.settle(userId, costCredits, stableTraceId, BIZ_TYPE_CREATE, "画面生成结算");
            }
            needCompensate = false;

            return buildGenRecordVO(record, taskResponse);
        } finally {
            if (needCompensate && costCredits != null && costCredits.compareTo(BigDecimal.ZERO) > 0) {
                try {
                    accountUpdateService.refund(userId, costCredits, stableTraceId, BIZ_TYPE_CREATE, "画面生成失败退款");
                } catch (Exception refundEx) {
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.40",
                                    userId,
                                    costCredits,
                                    stableTraceId),
                            refundEx);
                }
            }
        }
    }

    @Override
    public AudioTaskVO generateAudio(GenerateAudioRequest request, Long userId) {
        return generateAudioForParent(request, userId, null);
    }

    @Override
    public BillingQuoteVO quoteAudio(GenerateAudioRequest request, Long userId) {
        PreparedAudioBillingPlan plan = prepareAudioBillingPlan(request, userId, null, null);
        PreparedMediaBillingInput prepared = mediaBillingQuotePreparer.prepareAudioBilling(plan.mediaRequest());
        BillingCalcResult result =
                billingPreHoldCalculationService.calculate(prepared.modelConfig(), prepared.billingInput());
        if (result == null || !result.isMatched()) {
            throw new ServiceException(
                    result == null
                            ? Messages.get("error.application_core.billing.service.impl.billing_facade_service_impl.4")
                            : result.getErrorMessage());
        }
        return billingQuoteAssembler.single("STORYBOARD_AUDIO", prepared.modelConfig(), result, 1);
    }

    private PreparedAudioBillingPlan prepareAudioBillingPlan(
            GenerateAudioRequest request, Long userId, Long parentTaskId, String parentExecutionTraceId) {
        if (request == null || userId == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);
        creationStepService.checkStepUnlocked(
                storyboard.getProjectId(), storyboard.getEpisodeId(), userId, CreationStepEnum.AUDIO.getValue());

        ResolvedVoice resolved = resolveVoice(request);
        validateCommonAudioParams(request);
        String ttsText = DialogueTextSanitizer.sanitize(request.getTtsText());
        if (StrUtil.isBlank(ttsText)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.41",
                    userId,
                    StrUtil.length(request.getTtsText())));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.13"));
        }
        if (ttsText.length() > TTS_TEXT_MAX_LENGTH) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.42",
                    userId,
                    resolved.modelCode,
                    ttsText.length(),
                    TTS_TEXT_MAX_LENGTH));
            throw TaskErrorPresentation.fromCode(
                    TaskErrorCode.USER_INPUT_TOO_LONG,
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.28"));
        }

        String requestedEmotion = StrUtil.trimToEmpty(request.getEmotion());
        if (StrUtil.isNotBlank(requestedEmotion)
                && CollectionUtil.isNotEmpty(resolved.supportedEmotions)
                && !resolved.supportedEmotions.contains(requestedEmotion)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.43",
                    userId,
                    resolved.modelCode,
                    requestedEmotion,
                    resolved.supportedEmotions));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.voice_preview_service_impl.5"));
        }

        MediaAudioGenerateRequest mediaReq = new MediaAudioGenerateRequest();
        mediaReq.setUserId(userId);
        mediaReq.setProjectId(storyboard.getProjectId());
        mediaReq.setEpisodeId(storyboard.getEpisodeId());
        mediaReq.setModelName(resolved.modelCode);
        mediaReq.setCapabilityCode(resolved.capabilityCode);
        mediaReq.setTtsText(ttsText);
        mediaReq.setVoiceCode(resolved.voiceCode);
        mediaReq.setLanguage(resolved.language);
        mediaReq.setEmotion(StrUtil.isNotBlank(requestedEmotion) ? requestedEmotion : resolved.defaultEmotion);
        mediaReq.setEmotionScale(request.getEmotionScale());
        mediaReq.setSpeechRate(request.getSpeechRate());
        mediaReq.setLoudnessRate(request.getLoudnessRate());
        mediaReq.setPitch(request.getPitch() != null ? request.getPitch() : resolved.defaultPitch);
        mediaReq.setAudioFormat(
                StrUtil.isNotBlank(request.getAudioFormat()) ? request.getAudioFormat() : resolved.audioFormat);
        mediaReq.setSampleRate(request.getSampleRate() != null ? request.getSampleRate() : resolved.sampleRate);
        mediaReq.setParentTaskId(parentTaskId);
        Map<String, Object> options = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(parentExecutionTraceId)) {
            options.put("parentExecutionTraceId", parentExecutionTraceId);
        }
        mediaReq.setOptions(options.isEmpty() ? null : options);
        return new PreparedAudioBillingPlan(storyboard, resolved, ttsText, mediaReq);
    }

    private record PreparedAudioBillingPlan(
            RightHandStoryboard storyboard,
            ResolvedVoice resolvedVoice,
            String ttsText,
            MediaAudioGenerateRequest mediaRequest) {}

    @Override
    public AudioTaskVO generateAudioForParent(GenerateAudioRequest request, Long userId, Long parentTaskId) {
        return generateAudioForParent(request, userId, parentTaskId, null);
    }

    @Override
    public AudioTaskVO generateAudioForParent(
            GenerateAudioRequest request, Long userId, Long parentTaskId, String parentExecutionTraceId) {
        PreparedAudioBillingPlan plan = prepareAudioBillingPlan(request, userId, parentTaskId, parentExecutionTraceId);
        mediaBillingQuotePreparer.prepareAudioBilling(plan.mediaRequest());
        RightHandStoryboard storyboard = plan.storyboard();
        ResolvedVoice resolved = plan.resolvedVoice();
        String ttsText = plan.ttsText();

        RightHandAudioRecord task = new RightHandAudioRecord();
        task.setUserId(userId);
        task.setProjectId(storyboard.getProjectId());
        task.setEpisodeId(storyboard.getEpisodeId());
        task.setStoryboardId(request.getStoryboardId());
        task.setAudioSource(AUDIO_SOURCE_AI);
        task.setAudioUrl(null);
        task.setTtsText(ttsText);
        task.setVoiceModelId(resolved.modelId);
        task.setTimbreCode(resolved.voiceCode);
        task.setEnableLipSync(0);
        task.setStatus(MediaTaskStatus.PROCESSING.name());
        task.setVoiceLibraryId(resolved.voiceLibraryId);
        task.setDelFlag(DEL_FLAG_NORMAL);
        task.setCreateBy(String.valueOf(userId));
        task.setCreateTime(DateUtils.getNowDate());
        rightHandAudioRecordService.save(task);

        MediaAudioGenerateRequest mediaReq = plan.mediaRequest();
        mediaReq.setBizTaskId(task.getId());
        mediaReq.setBizTaskType("audio_record");

        MediaTaskResponse mediaResp;
        try {
            mediaResp = mediaGenerationService.generateAudio(mediaReq);
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.44",
                            task.getId()),
                    ex);
            ServiceException presented = TaskErrorPresentation.fromThrowable(ex, "配音失败");
            task.setStatus(MediaTaskStatus.FAILED.name());
            task.setErrorMessage(presented.getMessage());
            task.setUpdateBy(String.valueOf(userId));
            task.setUpdateTime(DateUtils.getNowDate());
            rightHandAudioRecordService.updateById(task);
            throw presented;
        }

        task.setTtsMediaTaskId(mediaResp.getTaskId());
        if (MediaTaskStatus.SUCCEEDED.name().equals(mediaResp.getStatus())) {
            if (StrUtil.isNotBlank(mediaResp.getOssUrl())) {
                task.setAudioUrl(mediaResp.getOssUrl());
                task.setStatus(MediaTaskStatus.SUCCEEDED.name());
            } else {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.45",
                        task.getId(),
                        mediaResp.getTaskId()));
                task.setStatus(MediaTaskStatus.PROCESSING.name());
            }
        } else if (MediaTaskStatus.FAILED.name().equals(mediaResp.getStatus())) {
            task.setStatus(MediaTaskStatus.FAILED.name());
            String fallbackMessage = StrUtil.blankToDefault(
                    mediaResp.getUserMessage(),
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
            task.setErrorMessage(TaskErrorPresentation.toUserMessage(mediaResp.getErrorMessage(), fallbackMessage));
        } else {
            task.setStatus(MediaTaskStatus.PROCESSING.name());
        }
        task.setUpdateBy(String.valueOf(userId));
        task.setUpdateTime(DateUtils.getNowDate());
        LambdaUpdateWrapper<RightHandAudioRecord> ttsUpdate = Wrappers.lambdaUpdate();
        ttsUpdate.eq(RightHandAudioRecord::getId, task.getId());
        ttsUpdate.set(RightHandAudioRecord::getTtsMediaTaskId, task.getTtsMediaTaskId());
        ttsUpdate.set(RightHandAudioRecord::getStatus, task.getStatus());
        ttsUpdate.set(RightHandAudioRecord::getErrorMessage, task.getErrorMessage());
        if (StrUtil.isNotBlank(task.getAudioUrl())) {
            ttsUpdate.set(RightHandAudioRecord::getAudioUrl, task.getAudioUrl());
        }
        ttsUpdate.set(RightHandAudioRecord::getUpdateBy, task.getUpdateBy());
        ttsUpdate.set(RightHandAudioRecord::getUpdateTime, task.getUpdateTime());
        rightHandAudioRecordService.update(ttsUpdate);

        RightHandAudioRecord persisted = rightHandAudioRecordService.getById(task.getId());
        return buildAudioTaskVO(Objects.nonNull(persisted) ? persisted : task);
    }

    @Override
    public AudioTaskVO queryAudioTask(Long taskId, Long userId) {
        if (Objects.isNull(taskId) || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.46",
                    taskId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        RightHandAudioRecord task = rightHandAudioRecordService.getById(taskId);
        if (Objects.isNull(task) || !Objects.equals(DEL_FLAG_NORMAL, task.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.47", taskId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(task.getUserId(), userId)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.48",
                    taskId,
                    task.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.3"));
        }
        return buildAudioTaskVO(task);
    }

    private static class ResolvedVoice {
        Long voiceLibraryId;
        Long modelId;
        String modelCode;
        String capabilityCode;
        String voiceCode;
        String language;
        String defaultEmotion;
        Integer defaultPitch;
        String audioFormat;
        Integer sampleRate;

        java.util.List<String> supportedEmotions;
    }

    private ResolvedVoice resolveVoice(GenerateAudioRequest request) {
        ResolvedVoice r = new ResolvedVoice();
        if (Objects.nonNull(request.getVoiceLibraryId())) {
            cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary voice =
                    rightHandAiVoiceLibraryService.getById(request.getVoiceLibraryId());
            if (Objects.isNull(voice)
                    || !Objects.equals(STATUS_NORMAL, voice.getStatus())
                    || !Objects.equals(DEL_FLAG_NORMAL, voice.getDelFlag())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.49",
                        request.getVoiceLibraryId()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
            }
            if (Objects.nonNull(voice.getOfflineTime())
                    && voice.getOfflineTime().getTime() <= System.currentTimeMillis()) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.50",
                        request.getVoiceLibraryId(),
                        voice.getOfflineTime()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.27"));
            }
            if (StrUtil.isBlank(voice.getVoiceCode())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.51",
                        request.getVoiceLibraryId()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
            }
            RightHandAiModel model = getAvailableAudioModel(voice.getModelId());
            r.voiceLibraryId = voice.getId();
            r.modelId = model.getId();
            r.modelCode = model.getModelCode();
            r.capabilityCode = model.getSelectedCapabilityCode();
            r.voiceCode = voice.getVoiceCode();
            r.language = voice.getLanguage();
            r.defaultPitch = voice.getDefaultPitch() == null
                    ? null
                    : voice.getDefaultPitch().intValue();
            r.audioFormat = voice.getAudioFormat();
            r.sampleRate = voice.getSampleRate();
            r.supportedEmotions = VoiceEmotionCapability.parseModelEmotions(model.getCapabilityJson());
            return r;
        }
        if (Objects.isNull(request.getVoiceModelId()) || StrUtil.isBlank(request.getTimbreCode())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.52",
                    request.getVoiceModelId(),
                    request.getTimbreCode()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
        }
        RightHandAiModel model = getAvailableAudioModel(request.getVoiceModelId());
        r.modelId = model.getId();
        r.modelCode = model.getModelCode();
        r.capabilityCode = model.getSelectedCapabilityCode();
        r.voiceCode = request.getTimbreCode();
        r.supportedEmotions = VoiceEmotionCapability.parseModelEmotions(model.getCapabilityJson());
        return r;
    }

    private java.util.List<String> parseSupportedEmotions(String capabilityJson) {
        return VoiceEmotionCapability.parseModelEmotions(capabilityJson);
    }

    private void validateCommonAudioParams(GenerateAudioRequest request) {
        if (Objects.nonNull(request.getEmotionScale())
                && (request.getEmotionScale() < 1 || request.getEmotionScale() > 5)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.53",
                    request.getEmotionScale()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.14"));
        }
        if (Objects.nonNull(request.getSpeechRate())
                && (request.getSpeechRate() < -50 || request.getSpeechRate() > 100)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.54",
                    request.getSpeechRate()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.15"));
        }
        if (Objects.nonNull(request.getLoudnessRate())
                && (request.getLoudnessRate() < -50 || request.getLoudnessRate() > 100)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.55",
                    request.getLoudnessRate()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.16"));
        }
        if (Objects.nonNull(request.getPitch()) && (request.getPitch() < -12 || request.getPitch() > 12)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.56",
                    request.getPitch()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.17"));
        }
        if (StrUtil.isNotBlank(request.getAudioFormat())) {
            String format = request.getAudioFormat().trim().toLowerCase(Locale.ROOT);
            if (!TTS_AUDIO_FORMATS.contains(format)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.57",
                        request.getAudioFormat()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.18"));
            }
            request.setAudioFormat(format);
        }
        if (Objects.nonNull(request.getSampleRate()) && !TTS_SAMPLE_RATES.contains(request.getSampleRate())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.58",
                    request.getSampleRate()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.19"));
        }
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void setFinalSelection(SetFinalSelectionRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);
        String recordType = request.getRecordType();
        Long recordId = request.getRecordId();

        if (Objects.equals(RECORD_TYPE_IMAGE, recordType) || Objects.equals(RECORD_TYPE_VIDEO, recordType)) {
            RightHandGenRecord targetRecord = rightHandGenRecordService.getById(recordId);
            if (Objects.isNull(targetRecord)
                    || !Objects.equals(DEL_FLAG_NORMAL, targetRecord.getDelFlag())
                    || !Objects.equals(targetRecord.getStoryboardId(), request.getStoryboardId())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.59",
                        recordId,
                        request.getStoryboardId(),
                        Objects.nonNull(targetRecord) ? targetRecord.getDelFlag() : null));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
            }
            if (!Objects.equals(targetRecord.getUserId(), userId)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.60",
                        recordId,
                        targetRecord.getUserId(),
                        userId));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
            }

            List<String> validGenTypes =
                    Objects.equals(RECORD_TYPE_IMAGE, recordType) ? IMAGE_GEN_TYPES : VIDEO_GEN_TYPES;
            if (!validGenTypes.contains(targetRecord.getGenType())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.61",
                        recordId,
                        targetRecord.getGenType(),
                        validGenTypes));
                throw new ServiceException(
                        Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.4"));
            }

            if (StrUtil.isBlank(targetRecord.getFileUrl())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.62", recordId));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.20"));
            }

            boolean composeTarget = GenTypeEnum.COMPOSE.getValue().equals(targetRecord.getGenType());
            List<String> mutexGenTypes;
            if (Objects.equals(RECORD_TYPE_IMAGE, recordType)) {
                mutexGenTypes = IMAGE_GEN_TYPES;
            } else {
                mutexGenTypes = composeTarget ? COMPOSE_VIDEO_GEN_TYPES : ORIGINAL_VIDEO_GEN_TYPES;
            }

            LambdaUpdateWrapper<RightHandGenRecord> resetWrapper = Wrappers.lambdaUpdate();
            resetWrapper.eq(RightHandGenRecord::getStoryboardId, request.getStoryboardId());
            resetWrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
            resetWrapper.in(RightHandGenRecord::getGenType, mutexGenTypes);
            resetWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
            resetWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
            resetWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
            rightHandGenRecordService.update(resetWrapper);

            boolean originalSourceChanged = Objects.equals(RECORD_TYPE_VIDEO, recordType)
                    && !composeTarget
                    && !Objects.equals(storyboard.getFinalVideoId(), recordId);
            if (originalSourceChanged) {
                LambdaUpdateWrapper<RightHandGenRecord> invalidateComposeWrapper = Wrappers.lambdaUpdate();
                invalidateComposeWrapper.eq(RightHandGenRecord::getStoryboardId, request.getStoryboardId());
                invalidateComposeWrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
                invalidateComposeWrapper.in(RightHandGenRecord::getGenType, COMPOSE_VIDEO_GEN_TYPES);
                invalidateComposeWrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
                invalidateComposeWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
                invalidateComposeWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
                invalidateComposeWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
                rightHandGenRecordService.update(invalidateComposeWrapper);
            }

            LambdaUpdateWrapper<RightHandGenRecord> selectWrapper = Wrappers.lambdaUpdate();
            selectWrapper.eq(RightHandGenRecord::getId, recordId);
            selectWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_YES);
            selectWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
            selectWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
            rightHandGenRecordService.update(selectWrapper);

            if (Objects.equals(RECORD_TYPE_IMAGE, recordType)) {
                storyboard.setFinalImageId(recordId);
            } else if (!composeTarget) {
                storyboard.setFinalVideoId(recordId);
            }
        } else if (Objects.equals(RECORD_TYPE_AUDIO, recordType)) {
            RightHandAudioRecord targetAudio = rightHandAudioRecordService.getById(recordId);
            if (Objects.isNull(targetAudio)
                    || !Objects.equals(DEL_FLAG_NORMAL, targetAudio.getDelFlag())
                    || !Objects.equals(targetAudio.getStoryboardId(), request.getStoryboardId())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.63",
                        recordId,
                        request.getStoryboardId(),
                        Objects.nonNull(targetAudio) ? targetAudio.getDelFlag() : null));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
            }
            if (!Objects.equals(targetAudio.getUserId(), userId)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.64",
                        recordId,
                        targetAudio.getUserId(),
                        userId));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
            }
            if (StrUtil.isBlank(targetAudio.getAudioUrl())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.65",
                        recordId,
                        targetAudio.getStatus()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.21"));
            }
            storyboard.setFinalAudioId(recordId);
        } else {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.66", recordType));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }

        storyboard.setUpdateTime(DateUtils.getNowDate());
        rightHandStoryboardService.updateById(storyboard);

        if (Objects.equals(RECORD_TYPE_VIDEO, recordType)) {
            creationStepService.tryAdvanceStepQuietly(
                    storyboard.getProjectId(), storyboard.getEpisodeId(), userId, CreationStepEnum.VIDEO.getValue());
        } else if (Objects.equals(RECORD_TYPE_AUDIO, recordType)) {
            creationStepService.tryAdvanceStepQuietly(
                    storyboard.getProjectId(), storyboard.getEpisodeId(), userId, CreationStepEnum.AUDIO.getValue());
        }
    }

    private RightHandStoryboard getStoryboardWithOwnerCheck(Long storyboardId, Long userId) {
        RightHandStoryboard storyboard = rightHandStoryboardService.getById(storyboardId);
        if (Objects.isNull(storyboard) || !Objects.equals(DEL_FLAG_NORMAL, storyboard.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.67", storyboardId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (!Objects.equals(storyboard.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.68",
                    storyboardId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        return storyboard;
    }

    private RightHandAiModel getAvailableModel(Long modelId) {
        RightHandAiModel model = rightHandAiModelService.getById(modelId);
        if (Objects.isNull(model)
                || !Objects.equals(STATUS_NORMAL, model.getStatus())
                || !Objects.equals(DEL_FLAG_NORMAL, model.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.69", modelId));
            throw new ServiceException(Messages.get("error.application_core.agent.agent_model_resolver.3"));
        }
        return model;
    }

    private RightHandAiModel getAvailableAudioModel(Long modelId) {
        var alias = modelDefinitions.alias(modelId);
        if (alias != null) modelId = alias.getModelId();
        RightHandAiModel model = getAvailableModel(modelId);
        if (!Objects.equals(
                MediaType.AUDIO.name().toLowerCase(Locale.ROOT),
                StrUtil.blankToDefault(model.getModelType(), "").toLowerCase(Locale.ROOT))) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.70",
                    modelId,
                    model.getModelType()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.23"));
        }
        if (modelDefinitions.definitions(model.getId()).isEmpty()) return model;
        RightHandAiModel selected = modelDefinitions.project(model, "audio");
        if (selected == null)
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.22"));
        return selected;
    }

    private String assemblePrompt(GenerateMediaRequest request, GenTypeEnum genType) {
        StringBuilder prompt = new StringBuilder();
        GenerationParams genParams = request.getGenParams();

        if (genParams == null) {
            if (StrUtil.isNotBlank(request.getUserInputText())) {
                prompt.append("[用户描述] ").append(request.getUserInputText()).append("; ");
            }
            return prompt.toString();
        }

        if (Objects.equals(GenTypeEnum.IMAGE, genType) || Objects.equals(GenTypeEnum.GRID, genType)) {
            appendIfNotBlank(prompt, "景别", genParams.getShotSize());
            appendIfNotBlank(prompt, "角度", genParams.getCameraAngle());
            appendIfNotBlank(prompt, "焦距", genParams.getFocalLength());
            appendIfNotBlank(prompt, "色调", genParams.getColorTone());
            appendIfNotBlank(prompt, "光线", genParams.getLighting());
            appendIfNotBlank(prompt, "曝光", genParams.getExposureBlur());
            appendIfNotBlank(prompt, "画面描述", genParams.getImagePrompt());
        }
        if (Objects.equals(GenTypeEnum.I2V, genType)
                || Objects.equals(GenTypeEnum.MULTI, genType)
                || Objects.equals(GenTypeEnum.EDGE, genType)) {
            appendIfNotBlank(prompt, "运镜", genParams.getCameraMovement());
            appendIfNotBlank(prompt, "拍摄手法", genParams.getShootingTechnique());
            appendIfNotBlank(prompt, "动作描述", genParams.getVideoPrompt());
        }
        if (StrUtil.isNotBlank(request.getUserInputText())) {
            prompt.append("[用户描述] ").append(request.getUserInputText()).append("; ");
        }
        return prompt.toString();
    }

    private void appendIfNotBlank(StringBuilder sb, String label, String value) {
        if (StrUtil.isNotBlank(value)) {
            sb.append("[").append(label).append("] ").append(value).append("; ");
        }
    }

    private String buildImageFinalPrompt(GenerateMediaRequest request, String assembledPrompt) {
        List<String> parts = new ArrayList<>();
        parts.add(assembledPrompt);
        if (request.getGenParams() != null) {
            appendPromptLibContent(parts, request.getGenParams().getShotSize());
            appendPromptLibContent(parts, request.getGenParams().getCameraAngle());
            appendPromptLibContent(parts, request.getGenParams().getColorTone());
            appendPromptLibContent(parts, request.getGenParams().getFocalLength());
            appendPromptLibContent(parts, request.getGenParams().getLighting());
            appendPromptLibContent(parts, request.getGenParams().getExposureBlur());
        }
        return parts.stream().filter(StringUtils::isNotEmpty).collect(Collectors.joining(", "));
    }

    private String buildVideoFinalPrompt(GenerateMediaRequest request, String assembledPrompt) {
        List<String> parts = new ArrayList<>();
        parts.add(assembledPrompt);
        if (request.getGenParams() != null) {
            appendPromptLibContent(parts, request.getGenParams().getCameraMovement());
            appendPromptLibContent(parts, request.getGenParams().getShootingTechnique());
        }
        return parts.stream().filter(StringUtils::isNotEmpty).collect(Collectors.joining(", "));
    }

    private static final java.util.concurrent.ConcurrentHashMap<String, CachedPromptValue> PROMPT_LIB_CACHE =
            new java.util.concurrent.ConcurrentHashMap<>();

    private static final long PROMPT_LIB_CACHE_TTL_MILLIS = 10L * 60L * 1000L;

    private static final int PROMPT_LIB_CACHE_MAX_SIZE = 1024;

    private record CachedPromptValue(String content, long expireAt) {}

    private void appendPromptLibContent(List<String> parts, String promptName) {
        if (StringUtils.isEmpty(promptName)) {
            return;
        }
        long now = System.currentTimeMillis();
        CachedPromptValue cached = PROMPT_LIB_CACHE.get(promptName);
        if (cached != null && cached.expireAt > now) {
            if (StringUtils.isNotEmpty(cached.content)) {
                parts.add(cached.content);
            }
            return;
        }
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.<RightHandPromptLib>lambdaQuery()
                .eq(RightHandPromptLib::getPromptName, promptName)
                .eq(RightHandPromptLib::getDelFlag, "0")
                .eq(RightHandPromptLib::getStatus, "0")
                .last("LIMIT 1");
        RightHandPromptLib promptLib =
                rightHandPromptLibService.list(wrapper).stream().findFirst().orElse(null);
        String content = (promptLib != null && StringUtils.isNotEmpty(promptLib.getPromptContent()))
                ? promptLib.getPromptContent()
                : "";
        if (PROMPT_LIB_CACHE.size() > PROMPT_LIB_CACHE_MAX_SIZE) {
            PROMPT_LIB_CACHE.clear();
        }
        PROMPT_LIB_CACHE.put(promptName, new CachedPromptValue(content, now + PROMPT_LIB_CACHE_TTL_MILLIS));
        if (StringUtils.isNotEmpty(content)) {
            parts.add(content);
        }
    }

    private List<String> fetchAllAssetUrlsFromRequest(GenerateMediaRequest request) {
        if (request.getGenParams() == null) {
            return Collections.emptyList();
        }
        Set<Long> allAssetIds = new LinkedHashSet<>();
        parseAndCollectIds(allAssetIds, request.getGenParams().getCharacterIds());
        parseAndCollectIds(allAssetIds, request.getGenParams().getPropIds());
        parseAndCollectIds(allAssetIds, request.getGenParams().getSceneIds());
        parseAndCollectIds(allAssetIds, request.getGenParams().getPoseIds());
        parseAndCollectIds(allAssetIds, request.getGenParams().getExpressionIds());
        parseAndCollectIds(allAssetIds, request.getGenParams().getEffectIds());
        parseAndCollectIds(allAssetIds, request.getGenParams().getSketchIds());
        if (allAssetIds.isEmpty()) {
            return Collections.emptyList();
        }
        LambdaQueryWrapper<RightHandComicAsset> wrapper = Wrappers.<RightHandComicAsset>lambdaQuery()
                .in(RightHandComicAsset::getId, allAssetIds)
                .eq(RightHandComicAsset::getDelFlag, "0");
        return rightHandComicAssetService.list(wrapper).stream()
                .map(RightHandComicAsset::getImageUrl)
                .filter(StringUtils::isNotEmpty)
                .collect(Collectors.toList());
    }

    private void validateGenParamsForProject(
            cn.tolim.righthand.application.core.domain.dto.GenerationParams genParams,
            boolean isEconomyMode,
            boolean isImageGen) {
        if (genParams == null) {
            return;
        }

        if (isEconomyMode) {
            log.info(Messages.get("log.application_core.service.impl.media_generation_biz_service_impl.11"));
            return;
        }

        log.info(Messages.get("log.application_core.service.impl.media_generation_biz_service_impl.12"));

        validateAssetIdsExistForProject(genParams);

        validatePromptParamsExistForProject(genParams);
    }

    private void validateAssetIdsExistForProject(
            cn.tolim.righthand.application.core.domain.dto.GenerationParams genParams) {
        Set<Long> allAssetIds = new LinkedHashSet<>();
        parseAndCollectIds(allAssetIds, genParams.getSceneIds());
        parseAndCollectIds(allAssetIds, genParams.getCharacterIds());
        parseAndCollectIds(allAssetIds, genParams.getPropIds());
        parseAndCollectIds(allAssetIds, genParams.getPoseIds());
        parseAndCollectIds(allAssetIds, genParams.getExpressionIds());
        parseAndCollectIds(allAssetIds, genParams.getEffectIds());
        parseAndCollectIds(allAssetIds, genParams.getSketchIds());

        if (allAssetIds.isEmpty()) {
            return;
        }

        LambdaQueryWrapper<RightHandComicAsset> wrapper = Wrappers.<RightHandComicAsset>lambdaQuery()
                .in(RightHandComicAsset::getId, allAssetIds)
                .eq(RightHandComicAsset::getDelFlag, "0");
        List<RightHandComicAsset> existAssets = rightHandComicAssetService.list(wrapper);
        Set<Long> existIds =
                existAssets.stream().map(RightHandComicAsset::getId).collect(Collectors.toSet());

        Set<Long> missingIds = new LinkedHashSet<>(allAssetIds);
        missingIds.removeAll(existIds);
        if (!missingIds.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.71", missingIds));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.42"));
        }
    }

    private void validatePromptParamsExistForProject(
            cn.tolim.righthand.application.core.domain.dto.GenerationParams genParams) {
        Map<String, String> fieldNameMap = new LinkedHashMap<>();
        if (StrUtil.isNotBlank(genParams.getShotSize())) {
            fieldNameMap.put(genParams.getShotSize(), "景别");
        }
        if (StrUtil.isNotBlank(genParams.getCameraAngle())) {
            fieldNameMap.put(genParams.getCameraAngle(), "拍摄角度");
        }
        if (StrUtil.isNotBlank(genParams.getFocalLength())) {
            fieldNameMap.put(genParams.getFocalLength(), "焦距");
        }
        if (StrUtil.isNotBlank(genParams.getColorTone())) {
            fieldNameMap.put(genParams.getColorTone(), "色彩色调");
        }
        if (StrUtil.isNotBlank(genParams.getLighting())) {
            fieldNameMap.put(genParams.getLighting(), "光线");
        }
        if (StrUtil.isNotBlank(genParams.getExposureBlur())) {
            fieldNameMap.put(genParams.getExposureBlur(), "曝光虚化");
        }
        if (StrUtil.isNotBlank(genParams.getCameraMovement())) {
            fieldNameMap.put(genParams.getCameraMovement(), "运镜");
        }
        if (StrUtil.isNotBlank(genParams.getShootingTechnique())) {
            fieldNameMap.put(genParams.getShootingTechnique(), "拍摄技法");
        }

        if (fieldNameMap.isEmpty()) {
            return;
        }

        Set<String> promptNames = fieldNameMap.keySet();
        LambdaQueryWrapper<RightHandPromptLib> wrapper = Wrappers.<RightHandPromptLib>lambdaQuery()
                .in(RightHandPromptLib::getPromptName, promptNames)
                .eq(RightHandPromptLib::getDelFlag, DEL_FLAG_NORMAL)
                .eq(RightHandPromptLib::getStatus, STATUS_NORMAL);
        List<RightHandPromptLib> existPrompts = rightHandPromptLibService.list(wrapper);
        Set<String> existNames =
                existPrompts.stream().map(RightHandPromptLib::getPromptName).collect(Collectors.toSet());

        List<String> invalidItems = new ArrayList<>();
        for (Map.Entry<String, String> entry : fieldNameMap.entrySet()) {
            if (!existNames.contains(entry.getKey())) {
                invalidItems.add(entry.getValue() + "「" + entry.getKey() + "」");
            }
        }
        if (!invalidItems.isEmpty()) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.72", invalidItems));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.23"));
        }
    }

    private void parseAndCollectIds(Set<Long> target, String idsStr) {
        if (StringUtils.isEmpty(idsStr)) {
            return;
        }
        for (String idStr : idsStr.split(",")) {
            String trimmed = idStr.trim();
            if (StringUtils.isNotEmpty(trimmed)) {
                try {
                    target.add(Long.parseLong(trimmed));
                } catch (NumberFormatException e) {
                    log.warn(Messages.get(
                            "log.application_core.service.impl.media_generation_biz_service_impl.10", trimmed));
                }
            }
        }
    }

    private Long validateProjectAndEpisode(Long projectId, Long episodeId, Long userId) {
        RightHandComicProject project =
                rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                        .eq(RightHandComicProject::getId, projectId)
                        .eq(RightHandComicProject::getUserId, userId)
                        .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL));
        if (project == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.project.service.impl.user_project_business_service_impl.8"));
        }
        boolean isMovie = ProjectTypeEnum.MOVIE.getValue().equals(project.getProjectType());
        if (isMovie) {
            return 0L;
        }
        if (episodeId == null || episodeId <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.23"));
        }
        RightHandComicEpisode episode =
                rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .eq(RightHandComicEpisode::getId, episodeId)
                        .eq(RightHandComicEpisode::getProjectId, projectId)
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL));
        if (episode == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.generation.service.generation_resource_resolver.3"));
        }
        return episodeId;
    }

    private static final long BILLING_TRACE_BUCKET_MS = 10_000L;

    private String resolveVideoAspectRatio(
            GenerateMediaRequest request, RightHandComicProject project, AiModelConfigVo modelConfig) {
        return ModelCapabilityResolver.resolveVideoAspectRatio(
                modelConfig, resolveVideoAspectRatioCandidate(request, project));
    }

    private String resolveVideoAspectRatioCandidate(GenerateMediaRequest request, RightHandComicProject project) {
        String requestValue = Objects.isNull(request) ? null : request.getAspectRatio();
        String projectValue = Objects.isNull(project) ? null : project.getAspectRatio();
        return StrUtil.trimToNull(StrUtil.isNotBlank(requestValue) ? requestValue : projectValue);
    }

    private String buildStableBillingTraceId(
            Long userId, GenerateMediaRequest request, String assembledPrompt, String videoAspectRatioCandidate) {
        StringBuilder sb = new StringBuilder();
        sb.append("sb-gen:")
                .append(userId)
                .append('|')
                .append(request.getStoryboardId())
                .append('|')
                .append(request.getGenType())
                .append('|')
                .append(request.getModelId())
                .append('|')
                .append(assembledPrompt == null ? "" : assembledPrompt)
                .append('|')
                .append(request.getBaseImageId() == null ? "" : request.getBaseImageId())
                .append('|')
                .append(request.getFirstImageId() == null ? "" : request.getFirstImageId())
                .append('|')
                .append(request.getLastImageId() == null ? "" : request.getLastImageId())
                .append('|')
                .append(request.getVideoDuration() == null ? "" : request.getVideoDuration())
                .append('|')
                .append(StrUtil.blankToDefault(videoAspectRatioCandidate, ""))
                .append('|')
                .append(JSON.toJSONString(request.getGenParams()))
                .append('|')
                .append(System.currentTimeMillis() / BILLING_TRACE_BUCKET_MS);
        return cn.hutool.crypto.digest.DigestUtil.sha256Hex(sb.toString());
    }

    private StoryboardVO buildStoryboardVO(RightHandStoryboard s) {
        RightHandGenRecord rec = resolveFinalImageRecord(s.getId(), s.getUserId());
        String finalImageUrl = (Objects.nonNull(rec) && StrUtil.isNotBlank(rec.getFileUrl())) ? rec.getFileUrl() : null;
        RightHandGenRecord videoRec = resolveFinalVideoRecord(s);
        String finalVideoUrl =
                (Objects.nonNull(videoRec) && StrUtil.isNotBlank(videoRec.getFileUrl())) ? videoRec.getFileUrl() : null;
        RightHandGenRecord composeRec = resolveFinalComposeVideoRecord(s.getId(), s.getUserId());
        String finalComposeVideoUrl = (Objects.nonNull(composeRec) && StrUtil.isNotBlank(composeRec.getFileUrl()))
                ? composeRec.getFileUrl()
                : null;
        return buildStoryboardVO(s, finalImageUrl, parseReferenceImages(rec), finalVideoUrl, finalComposeVideoUrl);
    }

    private StoryboardVO buildStoryboardVO(RightHandStoryboard s, String finalImageUrl) {
        return buildStoryboardVO(s, finalImageUrl, null, null, null);
    }

    private StoryboardVO buildStoryboardVO(
            RightHandStoryboard s,
            String finalImageUrl,
            List<StoryboardRefImageVO> referenceImages,
            String finalVideoUrl,
            String finalComposeVideoUrl) {
        return StoryboardVO.builder()
                .id(s.getId())
                .projectId(s.getProjectId())
                .episodeId(s.getEpisodeId())
                .sortOrder(s.getSortOrder())
                .title(s.getTitle())
                .storyScript(s.getStoryScript())
                .dialogueText(s.getDialogueText())
                .subtitleText(DialogueSubtitleFormatter.format(s.getDialogueText()))
                .finalImageId(s.getFinalImageId())
                .finalVideoId(s.getFinalVideoId())
                .finalAudioId(s.getFinalAudioId())
                .finalImageUrl(finalImageUrl)
                .finalVideoUrl(finalVideoUrl)
                .finalComposeVideoUrl(finalComposeVideoUrl)
                .referenceImages(referenceImages)
                .createTime(s.getCreateTime())
                .build();
    }

    private RightHandGenRecord resolveFinalImageRecord(Long storyboardId, Long userId) {
        if (Objects.isNull(storyboardId) || Objects.isNull(userId)) {
            return null;
        }
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandGenRecord::getFileUrl, RightHandGenRecord::getId, RightHandGenRecord::getGenParams);
        wrapper.eq(RightHandGenRecord::getStoryboardId, storyboardId);
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.eq(RightHandGenRecord::getIsSelected, SELECTED_YES);
        wrapper.in(RightHandGenRecord::getGenType, IMAGE_GEN_TYPES);
        wrapper.orderByDesc(RightHandGenRecord::getId);
        wrapper.last("LIMIT 1");
        return rightHandGenRecordService.list(wrapper).stream().findFirst().orElse(null);
    }

    private RightHandGenRecord resolveFinalVideoRecord(RightHandStoryboard storyboard) {
        if (Objects.isNull(storyboard)
                || Objects.isNull(storyboard.getFinalVideoId())
                || Objects.isNull(storyboard.getUserId())) {
            return null;
        }
        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(RightHandGenRecord::getFileUrl, RightHandGenRecord::getId, RightHandGenRecord::getGenType);
        wrapper.eq(RightHandGenRecord::getId, storyboard.getFinalVideoId());
        wrapper.eq(RightHandGenRecord::getUserId, storyboard.getUserId());
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.in(RightHandGenRecord::getGenType, ORIGINAL_VIDEO_GEN_TYPES);
        wrapper.last("LIMIT 1");
        return rightHandGenRecordService.list(wrapper).stream().findFirst().orElse(null);
    }

    @Override
    public StoryboardVO getStoryboardDetail(StoryboardDetailRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getId(), userId);
        StoryboardVO vo = buildStoryboardVO(storyboard);
        vo.setImagePrompt(storyboard.getImagePrompt());
        vo.setScriptImageReferences(storyboardImageBindings.forDisplay(storyboard.getScriptImageReferences()));
        vo.setImagePromptReferences(storyboardImageBindings.forDisplay(storyboard.getImagePromptReferences()));
        vo.setVideoPrompt(storyboard.getVideoPrompt());
        vo.setVideoPromptImage(storyboard.getVideoPromptImage());
        vo.setGridType(storyboard.getGridType());
        fillRecommendedDuration(storyboard, vo);
        fillVoiceoverInfo(Collections.singletonList(storyboard), Collections.singletonList(vo), userId);
        return vo;
    }

    private void fillRecommendedDuration(RightHandStoryboard storyboard, StoryboardVO vo) {
        String creationMode = resolveStoryboardCreationMode(storyboard);
        boolean useStoryboardSuggestion = Objects.equals(CreationModeEnum.MULTI.getValue(), creationMode)
                || Objects.equals(CreationModeEnum.PRO.getValue(), creationMode)
                || Objects.equals(CreationModeEnum.AUTO_GRID.getValue(), creationMode);
        Integer duration = useStoryboardSuggestion
                ? StoryboardDurationResolver.parseRecommendedDuration(storyboard.getScriptParams())
                : null;
        if (Objects.nonNull(duration)) {
            vo.setRecommendedDurationSeconds(duration);
            vo.setRecommendedDurationSource(StoryboardDurationResolver.SOURCE_STORYBOARD_SUGGESTION);
            vo.setRecommendedDurationDescription("分镜建议" + duration + "秒，切换模型后按模型支持档位向上调整");
            return;
        }

        AiModelConfigVo defaultModel = resolveDefaultVideoModel(creationMode);
        duration = StoryboardDurationResolver.resolveModelDefaultDuration(defaultModel);
        vo.setRecommendedDurationSeconds(duration);
        vo.setRecommendedDurationSource(StoryboardDurationResolver.SOURCE_MODEL_DEFAULT);
        vo.setRecommendedDurationDescription(
                Objects.nonNull(duration) ? "模式默认" + duration + "秒，切换模型后按模型支持档位向上调整" : "当前模式未配置默认秒数");
    }

    private String resolveStoryboardCreationMode(RightHandStoryboard storyboard) {
        if (Objects.nonNull(storyboard.getEpisodeId()) && storyboard.getEpisodeId() > 0) {
            RightHandComicEpisode episode = rightHandComicEpisodeService
                    .list(Wrappers.<RightHandComicEpisode>lambdaQuery()
                            .select(RightHandComicEpisode::getId, RightHandComicEpisode::getCreationMode)
                            .eq(RightHandComicEpisode::getId, storyboard.getEpisodeId())
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(episode) && StrUtil.isNotBlank(episode.getCreationMode())) {
                return episode.getCreationMode().trim();
            }
        }
        if (Objects.nonNull(storyboard.getProjectId()) && storyboard.getProjectId() > 0) {
            RightHandComicProject project = rightHandComicProjectService
                    .list(Wrappers.<RightHandComicProject>lambdaQuery()
                            .select(RightHandComicProject::getId, RightHandComicProject::getDefaultCreationMode)
                            .eq(RightHandComicProject::getId, storyboard.getProjectId())
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(project) && StrUtil.isNotBlank(project.getDefaultCreationMode())) {
                return project.getDefaultCreationMode().trim();
            }
        }
        return "";
    }

    private AiModelConfigVo resolveDefaultVideoModel(String creationMode) {
        String funcCode;
        if (Objects.equals(CreationModeEnum.PRO.getValue(), creationMode)) {
            funcCode = FUNC_CODE_STORYBOARD_VIDEO_MULTI_PRO;
        } else if (Objects.equals(CreationModeEnum.AUTO_GRID.getValue(), creationMode)) {
            funcCode = FUNC_CODE_STORYBOARD_VIDEO_GRID;
        } else if (Objects.equals(CreationModeEnum.I2V.getValue(), creationMode)) {
            funcCode = FUNC_CODE_STORYBOARD_VIDEO_IMAGE;
        } else {
            funcCode = FUNC_CODE_STORYBOARD_VIDEO;
        }
        try {
            List<AiModelVO> models = aiModelBusinessService.listAvailableModelsByFuncCode(funcCode);
            if (CollectionUtil.isEmpty(models) || StrUtil.isBlank(models.get(0).getModelCode())) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.73",
                        creationMode,
                        funcCode));
                return null;
            }
            return aiModelConfigService.selectByModelCode(models.get(0).getModelCode());
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.74",
                            creationMode,
                            funcCode),
                    e);
            return null;
        }
    }

    @Override
    public List<GenRecordVO> listGenRecords(GenRecordListRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);

        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.eq(RightHandGenRecord::getStoryboardId, request.getStoryboardId());
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);

        if (StrUtil.isNotBlank(request.getGenType())) {
            String genType = request.getGenType();
            if (TYPE_IMAGE.equals(genType)) {
                wrapper.in(RightHandGenRecord::getGenType, IMAGE_GEN_TYPES);
            } else if (TYPE_VIDEO.equals(genType)) {
                wrapper.in(RightHandGenRecord::getGenType, ORIGINAL_VIDEO_GEN_TYPES);
            } else if (TYPE_COMPOSE.equals(genType)) {
                wrapper.in(RightHandGenRecord::getGenType, COMPOSE_VIDEO_GEN_TYPES);
            } else {
                wrapper.eq(RightHandGenRecord::getGenType, genType);
            }
        }

        wrapper.orderByDesc(RightHandGenRecord::getCreateTime);

        List<RightHandGenRecord> list = rightHandGenRecordService.list(wrapper);
        Map<Long, String> nameMap = computeDisplayNames(list, userId);
        return list.stream()
                .map(r -> buildGenRecordVO(r, null, nameMap.get(r.getId())))
                .collect(Collectors.toList());
    }

    @Override
    public cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest prepareVideoSoundtrack(
            cn.tolim.righthand.application.core.storyboard.dto.StoryboardSoundtrackRequest input, Long userId) {
        Long episodeId = validateProjectAndEpisode(input.projectId(), input.episodeId(), userId);
        RightHandGenRecord source = rightHandGenRecordService
                .list(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                        .eq(RightHandGenRecord::getId, input.sourceRecordId())
                        .eq(RightHandGenRecord::getUserId, userId)
                        .eq(RightHandGenRecord::getProjectId, input.projectId())
                        .eq(RightHandGenRecord::getEpisodeId, episodeId)
                        .eq(RightHandGenRecord::getStoryboardId, input.storyboardId())
                        .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                        .eq(RightHandGenRecord::getStatus, 1)
                        .in(RightHandGenRecord::getGenType, ORIGINAL_VIDEO_GEN_TYPES)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (source == null || StrUtil.isBlank(source.getFileUrl()))
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.24"));
        var parameters = new java.util.LinkedHashMap<String, Object>();
        if (input.request().getParameters() != null)
            parameters.putAll(input.request().getParameters());
        parameters.put("video_url", mediaUrlResolver.toFullUrl(source.getFileUrl()));
        var includes = new java.util.LinkedHashSet<>();
        if (parameters.get("include") instanceof List<?> list) includes.addAll(list);
        includes.add("video_url");
        parameters.put("include", List.copyOf(includes));
        var transport = new cn.tolim.righthand.application.core.media.dto.OfficialAudioGenerateRequest();
        transport.setModelCode(input.request().getModelCode());
        transport.setCapabilityCode(input.request().getCapabilityCode());
        transport.setParameters(parameters);
        transport.setRequestKey(input.request().getRequestKey());
        var request = transport.toInternal(userId);
        request.setBusinessFuncCode("storyboard.video.soundtrack");
        request.setProjectId(input.projectId());
        request.setEpisodeId(episodeId);
        request.setBizTaskId(source.getId());
        return request;
    }

    @Override
    public GenRecordVO getGenRecordDetail(GenRecordDetailRequest request, Long userId) {
        RightHandGenRecord record = rightHandGenRecordService.getById(request.getId());
        if (Objects.isNull(record) || !Objects.equals(DEL_FLAG_NORMAL, record.getDelFlag())) {
            log.error(Messages.get(
                    "log.application_core.service.impl.gen_result_callback_service_impl.3", request.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(record.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.75",
                    request.getId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.compose.service.impl.episode_final_video_download_service_impl.4"));
        }
        return buildGenRecordVO(record);
    }

    private static final String TYPE_IMAGE = "image";
    private static final String TYPE_VIDEO = "video";
    private static final String TYPE_COMPOSE = "compose";

    @Override
    public List<GenRecordVO> listGenRecordsByStoryboard(StoryboardGenRecordListRequest request, Long userId) {
        Long normalizedEpisodeId = validateProjectAndEpisode(request.getProjectId(), request.getEpisodeId(), userId);

        String type = request.getType();
        List<String> genTypes;
        if (TYPE_IMAGE.equals(type)) {
            genTypes = IMAGE_GEN_TYPES;
        } else if (TYPE_VIDEO.equals(type)) {
            genTypes = ORIGINAL_VIDEO_GEN_TYPES;
        } else if (TYPE_COMPOSE.equals(type)) {
            genTypes = COMPOSE_VIDEO_GEN_TYPES;
        } else {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.76",
                    request.getProjectId(),
                    normalizedEpisodeId,
                    type));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.43"));
        }

        LambdaQueryWrapper<RightHandGenRecord> wrapper = Wrappers.lambdaQuery();
        wrapper.select(
                RightHandGenRecord::getId,
                RightHandGenRecord::getStoryboardId,
                RightHandGenRecord::getUserId,
                RightHandGenRecord::getGenType,
                RightHandGenRecord::getFileUrl,
                RightHandGenRecord::getModelId,
                RightHandGenRecord::getUserInputText,
                RightHandGenRecord::getBaseImageId,
                RightHandGenRecord::getFirstImageId,
                RightHandGenRecord::getLastImageId,
                RightHandGenRecord::getVideoDuration,
                RightHandGenRecord::getSoundDesc,
                RightHandGenRecord::getCostCredits,
                RightHandGenRecord::getIsSelected,
                RightHandGenRecord::getStatus,
                RightHandGenRecord::getTaskId,
                RightHandGenRecord::getCreateTime,
                RightHandGenRecord::getDelFlag);
        wrapper.eq(RightHandGenRecord::getProjectId, request.getProjectId());
        wrapper.eq(RightHandGenRecord::getEpisodeId, normalizedEpisodeId);
        wrapper.eq(RightHandGenRecord::getUserId, userId);
        wrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        wrapper.in(RightHandGenRecord::getGenType, genTypes);
        wrapper.eq(
                Objects.nonNull(request.getStoryboardId()),
                RightHandGenRecord::getStoryboardId,
                request.getStoryboardId());
        wrapper.orderByDesc(RightHandGenRecord::getCreateTime);
        List<RightHandGenRecord> list = rightHandGenRecordService.list(wrapper);

        sortGenRecordsByStoryboardOrder(list, userId);
        Map<Long, String> nameMap = computeDisplayNames(list, userId);
        return list.stream()
                .map(r -> buildGenRecordVO(r, null, nameMap.get(r.getId())))
                .collect(Collectors.toList());
    }

    private void sortGenRecordsByStoryboardOrder(List<RightHandGenRecord> records, Long userId) {
        if (CollectionUtil.isEmpty(records)) {
            return;
        }
        Set<Long> storyboardIds = records.stream()
                .map(RightHandGenRecord::getStoryboardId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return;
        }

        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getId, RightHandStoryboard::getSortOrder)
                        .in(RightHandStoryboard::getId, storyboardIds)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, Long> sortOrderByStoryboardId = new HashMap<>();
        for (RightHandStoryboard storyboard : storyboards) {
            if (Objects.nonNull(storyboard.getId()) && Objects.nonNull(storyboard.getSortOrder())) {
                sortOrderByStoryboardId.put(storyboard.getId(), storyboard.getSortOrder());
            }
        }

        Comparator<RightHandGenRecord> comparator = Comparator.comparing(
                        (RightHandGenRecord record) -> sortOrderByStoryboardId.get(record.getStoryboardId()),
                        Comparator.nullsLast(Long::compareTo))
                .thenComparing(RightHandGenRecord::getStoryboardId, Comparator.nullsLast(Long::compareTo))
                .thenComparing(RightHandGenRecord::getCreateTime, Comparator.nullsLast(Comparator.reverseOrder()))
                .thenComparing(RightHandGenRecord::getId, Comparator.nullsLast(Comparator.reverseOrder()));
        records.sort(comparator);
    }

    private GenRecordVO buildGenRecordVO(RightHandGenRecord record) {
        return buildGenRecordVO(record, null, computeDisplayNameSingle(record));
    }

    private GenRecordVO buildGenRecordVO(RightHandGenRecord record, MediaTaskResponse taskResponse) {
        return buildGenRecordVO(record, taskResponse, computeDisplayNameSingle(record));
    }

    private GenRecordVO buildGenRecordVO(
            RightHandGenRecord record, MediaTaskResponse taskResponse, String displayName) {
        GenRecordVO.GenRecordVOBuilder builder = GenRecordVO.builder()
                .id(record.getId())
                .storyboardId(record.getStoryboardId())
                .displayName(displayName)
                .genType(record.getGenType())
                .fileUrl(record.getFileUrl())
                .modelId(record.getModelId())
                .userInputText(record.getUserInputText())
                .baseImageId(record.getBaseImageId())
                .firstImageId(record.getFirstImageId())
                .lastImageId(record.getLastImageId())
                .videoDuration(record.getVideoDuration())
                .soundDesc(record.getSoundDesc())
                .costCredits(record.getCostCredits())
                .isSelected(record.getIsSelected())
                .createTime(record.getCreateTime());
        if (taskResponse != null) {
            builder.taskId(taskResponse.getTaskId());
            builder.status(taskResponse.getStatus());
        }
        return builder.build();
    }

    private String displayNoun(String genType) {
        return VIDEO_GEN_TYPES.contains(genType) ? "视频" : "图片";
    }

    private String resolveShotNo(RightHandStoryboard sb) {
        if (Objects.isNull(sb)) {
            return null;
        }
        LinkedHashMap<String, Object> params = parseScriptParamsOrdered(sb.getScriptParams());
        Object no = params.get("镜号");
        if (Objects.nonNull(no) && StrUtil.isNotBlank(String.valueOf(no))) {
            return StrUtil.trim(String.valueOf(no));
        }
        if (Objects.nonNull(sb.getSortOrder())) {
            return formatGlobalShotNumber(sb.getSortOrder());
        }
        return String.valueOf(sb.getId());
    }

    private String buildDisplayName(String shotNo, String noun, int index) {
        return StrUtil.isNotBlank(shotNo) ? ("分镜" + shotNo + "-" + noun + index) : (noun + index);
    }

    private Map<Long, String> computeDisplayNames(List<RightHandGenRecord> records, Long userId) {
        Map<Long, String> out = new HashMap<>();
        if (CollectionUtil.isEmpty(records)) {
            return out;
        }
        Set<Long> sbIds = records.stream()
                .map(RightHandGenRecord::getStoryboardId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> shotNoById = new HashMap<>();
        if (CollectionUtil.isNotEmpty(sbIds)) {
            List<RightHandStoryboard> sbs = rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                    .select(
                            RightHandStoryboard::getId,
                            RightHandStoryboard::getScriptParams,
                            RightHandStoryboard::getSortOrder)
                    .in(RightHandStoryboard::getId, sbIds));
            for (RightHandStoryboard sb : sbs) {
                shotNoById.put(sb.getId(), resolveShotNo(sb));
            }
        }
        Map<Long, Integer> rankById = new HashMap<>();
        if (CollectionUtil.isNotEmpty(sbIds)) {
            List<RightHandGenRecord> all = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                    .select(
                            RightHandGenRecord::getId,
                            RightHandGenRecord::getStoryboardId,
                            RightHandGenRecord::getGenType)
                    .in(RightHandGenRecord::getStoryboardId, sbIds)
                    .eq(RightHandGenRecord::getUserId, userId)
                    .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
            Map<String, List<RightHandGenRecord>> groups = new HashMap<>();
            for (RightHandGenRecord r : all) {
                String key = r.getStoryboardId() + "|" + displayNoun(r.getGenType());
                groups.computeIfAbsent(key, k -> new ArrayList<>()).add(r);
            }
            for (List<RightHandGenRecord> group : groups.values()) {
                group.sort(Comparator.comparing(RightHandGenRecord::getId));
                int idx = 1;
                for (RightHandGenRecord r : group) {
                    rankById.put(r.getId(), idx++);
                }
            }
        }
        for (RightHandGenRecord r : records) {
            String shotNo = Objects.isNull(r.getStoryboardId()) ? null : shotNoById.get(r.getStoryboardId());
            out.put(
                    r.getId(),
                    buildDisplayName(shotNo, displayNoun(r.getGenType()), rankById.getOrDefault(r.getId(), 1)));
        }
        return out;
    }

    private String computeDisplayNameSingle(RightHandGenRecord record) {
        if (Objects.isNull(record)) {
            return null;
        }
        String noun = displayNoun(record.getGenType());
        Long sbId = record.getStoryboardId();
        if (Objects.isNull(sbId)) {
            return noun + "1";
        }
        RightHandStoryboard sb = rightHandStoryboardService
                .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getScriptParams,
                                RightHandStoryboard::getSortOrder)
                        .eq(RightHandStoryboard::getId, sbId)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        String shotNo = resolveShotNo(sb);
        List<String> category = VIDEO_GEN_TYPES.contains(record.getGenType()) ? VIDEO_GEN_TYPES : IMAGE_GEN_TYPES;
        long index = rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                .eq(RightHandGenRecord::getStoryboardId, sbId)
                .eq(RightHandGenRecord::getUserId, record.getUserId())
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .in(RightHandGenRecord::getGenType, category)
                .le(RightHandGenRecord::getId, record.getId()));
        return buildDisplayName(shotNo, noun, (int) Math.max(1L, index));
    }

    private AudioTaskVO buildAudioTaskVO(RightHandAudioRecord task) {
        MediaTaskResponse failure = null;
        if (MediaTaskStatus.FAILED.name().equals(task.getStatus()) && Objects.nonNull(task.getTtsMediaTaskId())) {
            try {
                failure = mediaGenerationService.queryTaskLocal(task.getTtsMediaTaskId());
            } catch (RuntimeException ex) {
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.77",
                        task.getId(),
                        task.getTtsMediaTaskId()));
            }
        }
        AudioTaskVO.AudioTaskVOBuilder builder = AudioTaskVO.builder()
                .id(task.getId())
                .storyboardId(task.getStoryboardId())
                .audioSource(task.getAudioSource())
                .audioUrl(task.getAudioUrl())
                .durationMs(task.getDurationMs())
                .ttsText(task.getTtsText())
                .voiceModelId(task.getVoiceModelId())
                .timbreCode(task.getTimbreCode())
                .enableLipSync(task.getEnableLipSync())
                .status(task.getStatus())
                .errorMessage(task.getErrorMessage())
                .voiceLibraryId(task.getVoiceLibraryId())
                .syncVideoUrl(task.getSyncVideoUrl())
                .lipSyncStatus(deriveLipSyncStatus(task))
                .createTime(task.getCreateTime());
        if (Objects.nonNull(failure)) {
            builder.errorCode(failure.getErrorCode())
                    .errorType(failure.getErrorType())
                    .errorSource(failure.getErrorSource())
                    .retryable(failure.isRetryable())
                    .billingStatus(failure.getBillingStatus())
                    .refundStatus(failure.getRefundStatus());
        }
        return builder.build();
    }

    private String deriveLipSyncStatus(RightHandAudioRecord task) {
        if (!Objects.equals(LIP_SYNC_ENABLED, task.getEnableLipSync())) {
            return null;
        }
        if (StrUtil.isNotBlank(task.getSyncVideoUrl())) {
            return MediaTaskStatus.SUCCEEDED.name();
        }
        if (Objects.isNull(task.getSyncMediaTaskId())) {
            return MediaTaskStatus.PROCESSING.name();
        }
        MediaTaskResponse mediaTask = mediaGenerationService.queryTaskLocal(task.getSyncMediaTaskId());
        if (Objects.isNull(mediaTask)) {
            return MediaTaskStatus.PROCESSING.name();
        }
        if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
            return MediaTaskStatus.FAILED.name();
        }
        if (MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())
                && StrUtil.isNotBlank(mediaTask.getOssUrl())) {
            return MediaTaskStatus.SUCCEEDED.name();
        }
        return MediaTaskStatus.PROCESSING.name();
    }

    @Override
    public GenRecordVO uploadStoryboardImage(UploadStoryboardImageRequest request, Long userId) {
        boolean isVideo = Objects.equals("video", request.getMediaType());
        if (isVideo && Objects.isNull(request.getVideoDuration())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.78",
                    request.getStoryboardId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.25"));
        }
        Long normalizedEpisodeId = validateProjectAndEpisode(request.getProjectId(), request.getEpisodeId(), userId);

        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);

        if (!Objects.equals(storyboard.getProjectId(), request.getProjectId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.79",
                    request.getStoryboardId(),
                    storyboard.getProjectId(),
                    request.getProjectId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.26"));
        }
        if (!Objects.equals(storyboard.getEpisodeId(), normalizedEpisodeId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.80",
                    request.getStoryboardId(),
                    storyboard.getEpisodeId(),
                    normalizedEpisodeId));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_workbench_service_impl.27"));
        }

        String relativeUrl = request.getImageUrl();
        if (!UploadedMediaPathValidator.isLegalRelativePath(relativeUrl)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.81",
                    request.getStoryboardId(),
                    userId,
                    relativeUrl));
            throw new ServiceException(
                    Messages.get("error.application_core.asset.service.impl.user_comic_asset_service_impl.3"));
        }
        String fullImageUrl = mediaUrlResolver.toFullUrl(relativeUrl);
        if (!isVideo) {
            OssProperties ossProperties = ossConfigManager.getOssProperties();
            String uploadMode = Objects.nonNull(ossProperties) ? ossProperties.getUploadMode() : null;
            boolean cloudMode = "oss".equalsIgnoreCase(uploadMode)
                    || "cos".equalsIgnoreCase(uploadMode)
                    || "qiniu".equalsIgnoreCase(uploadMode);
            if (cloudMode && !managedImageResourceValidator.isReadableImage(fullImageUrl)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.82",
                        request.getStoryboardId(),
                        userId,
                        fullImageUrl));
                throw new ServiceException(
                        Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.61"));
            }

            userImageUploadModerationGuard.checkUploadedOrThrow(fullImageUrl, "storyboard_upload", userId);
        }

        RightHandGenRecord record = new RightHandGenRecord();
        record.setUserId(userId);
        record.setProjectId(storyboard.getProjectId());
        record.setEpisodeId(storyboard.getEpisodeId());
        record.setStoryboardId(storyboard.getId());
        record.setGenType(isVideo ? GenTypeEnum.UPLOAD_VIDEO.getValue() : GenTypeEnum.IMAGE.getValue());
        record.setFileUrl(request.getImageUrl());
        record.setStatus(1);
        record.setIsSelected(SELECTED_NO);
        record.setPromptText("用户自行上传");
        record.setVideoDuration(isVideo ? Long.valueOf(request.getVideoDuration()) : null);
        record.setCostCredits(BigDecimal.ZERO);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateBy(String.valueOf(userId));
        record.setCreateTime(DateUtils.getNowDate());
        rightHandGenRecordService.save(record);

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.83",
                isVideo ? "video" : "image",
                record.getId(),
                storyboard.getId(),
                userId,
                record.getFileUrl()));

        return buildGenRecordVO(record);
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unsetFinalImage(SetFinalImageRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);

        RightHandGenRecord targetRecord = rightHandGenRecordService.getById(request.getRecordId());
        if (Objects.isNull(targetRecord)
                || !Objects.equals(DEL_FLAG_NORMAL, targetRecord.getDelFlag())
                || !Objects.equals(targetRecord.getStoryboardId(), request.getStoryboardId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.59",
                    request.getRecordId(),
                    request.getStoryboardId(),
                    Objects.nonNull(targetRecord) ? targetRecord.getDelFlag() : null));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(targetRecord.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.60",
                    request.getRecordId(),
                    targetRecord.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!IMAGE_GEN_TYPES.contains(targetRecord.getGenType())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.84",
                    request.getRecordId(),
                    targetRecord.getGenType()));
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.4"));
        }

        if (!Objects.equals(storyboard.getFinalImageId(), request.getRecordId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.85",
                    request.getStoryboardId(),
                    storyboard.getFinalImageId(),
                    request.getRecordId()));
            return;
        }

        LambdaUpdateWrapper<RightHandGenRecord> resetWrapper = Wrappers.lambdaUpdate();
        resetWrapper.eq(RightHandGenRecord::getStoryboardId, request.getStoryboardId());
        resetWrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        resetWrapper.in(RightHandGenRecord::getGenType, IMAGE_GEN_TYPES);
        resetWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
        resetWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
        resetWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
        rightHandGenRecordService.update(resetWrapper);

        LambdaUpdateWrapper<RightHandStoryboard> sbWrapper = Wrappers.lambdaUpdate();
        sbWrapper.eq(RightHandStoryboard::getId, request.getStoryboardId());
        sbWrapper.set(RightHandStoryboard::getFinalImageId, null);
        sbWrapper.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        sbWrapper.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
        rightHandStoryboardService.update(sbWrapper);

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.86",
                request.getStoryboardId(),
                request.getRecordId(),
                userId));
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void unsetFinalVideo(SetFinalImageRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);

        RightHandGenRecord targetRecord = rightHandGenRecordService.getById(request.getRecordId());
        if (Objects.isNull(targetRecord)
                || !Objects.equals(DEL_FLAG_NORMAL, targetRecord.getDelFlag())
                || !Objects.equals(targetRecord.getStoryboardId(), request.getStoryboardId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.59",
                    request.getRecordId(),
                    request.getStoryboardId(),
                    Objects.nonNull(targetRecord) ? targetRecord.getDelFlag() : null));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(targetRecord.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.60",
                    request.getRecordId(),
                    targetRecord.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!VIDEO_GEN_TYPES.contains(targetRecord.getGenType())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.87",
                    request.getRecordId(),
                    targetRecord.getGenType()));
            throw new ServiceException(
                    Messages.get("error.application_core.agent.impl.right_hand_agent_service_impl.4"));
        }

        if (GenTypeEnum.COMPOSE.getValue().equals(targetRecord.getGenType())) {
            LambdaUpdateWrapper<RightHandGenRecord> composeReset = Wrappers.lambdaUpdate();
            composeReset.eq(RightHandGenRecord::getId, request.getRecordId());
            composeReset.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
            composeReset.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
            composeReset.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
            rightHandGenRecordService.update(composeReset);
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.88",
                    request.getStoryboardId(),
                    request.getRecordId(),
                    userId));
            return;
        }

        if (!Objects.equals(storyboard.getFinalVideoId(), request.getRecordId())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.89",
                    request.getStoryboardId(),
                    storyboard.getFinalVideoId(),
                    request.getRecordId()));
            return;
        }

        LambdaUpdateWrapper<RightHandGenRecord> resetWrapper = Wrappers.lambdaUpdate();
        resetWrapper.eq(RightHandGenRecord::getStoryboardId, request.getStoryboardId());
        resetWrapper.eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL);
        resetWrapper.in(RightHandGenRecord::getGenType, ORIGINAL_VIDEO_GEN_TYPES);
        resetWrapper.set(RightHandGenRecord::getIsSelected, SELECTED_NO);
        resetWrapper.set(RightHandGenRecord::getUpdateBy, String.valueOf(userId));
        resetWrapper.set(RightHandGenRecord::getUpdateTime, DateUtils.getNowDate());
        rightHandGenRecordService.update(resetWrapper);

        LambdaUpdateWrapper<RightHandStoryboard> sbWrapper = Wrappers.lambdaUpdate();
        sbWrapper.eq(RightHandStoryboard::getId, request.getStoryboardId());
        sbWrapper.set(RightHandStoryboard::getFinalVideoId, null);
        sbWrapper.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
        sbWrapper.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
        rightHandStoryboardService.update(sbWrapper);

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.90",
                request.getStoryboardId(),
                request.getRecordId(),
                userId));
    }

    @Override
    public BatchOperationResultVO setFinalImageBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId) {
        return runFinalBatch(projectId, episodeId, items, userId, true, RECORD_TYPE_IMAGE);
    }

    @Override
    public BatchOperationResultVO setFinalVideoBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId) {
        return runFinalBatch(projectId, episodeId, items, userId, true, RECORD_TYPE_VIDEO);
    }

    @Override
    public BatchOperationResultVO unsetFinalImageBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId) {
        return runFinalBatch(projectId, episodeId, items, userId, false, RECORD_TYPE_IMAGE);
    }

    @Override
    public BatchOperationResultVO unsetFinalVideoBatch(
            Long projectId, Long episodeId, List<SetFinalImageRequest.Item> items, Long userId) {
        return runFinalBatch(projectId, episodeId, items, userId, false, RECORD_TYPE_VIDEO);
    }

    private BatchOperationResultVO runFinalBatch(
            Long projectId,
            Long episodeId,
            List<SetFinalImageRequest.Item> items,
            Long userId,
            boolean isSet,
            String recordType) {
        BatchOperationResultVO result = new BatchOperationResultVO();
        if (CollectionUtil.isEmpty(items)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.91",
                    userId,
                    isSet,
                    recordType));
            return result.summarize();
        }
        Long normalizedEpisodeId = validateProjectAndEpisode(projectId, episodeId, userId);
        for (SetFinalImageRequest.Item it : items) {
            Long sbId = it.getStoryboardId();
            Long recId = it.getRecordId();
            try {
                RightHandStoryboard probe = rightHandStoryboardService
                        .list(Wrappers.<RightHandStoryboard>lambdaQuery()
                                .select(
                                        RightHandStoryboard::getId,
                                        RightHandStoryboard::getProjectId,
                                        RightHandStoryboard::getEpisodeId,
                                        RightHandStoryboard::getUserId,
                                        RightHandStoryboard::getDelFlag)
                                .eq(RightHandStoryboard::getId, sbId)
                                .eq(RightHandStoryboard::getUserId, userId)
                                .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (Objects.isNull(probe)) {
                    result.addFailure(
                            recId,
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
                    continue;
                }
                if (!Objects.equals(probe.getProjectId(), projectId)
                        || !Objects.equals(probe.getEpisodeId(), normalizedEpisodeId)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.92",
                            sbId,
                            recId,
                            probe.getProjectId(),
                            probe.getEpisodeId(),
                            projectId,
                            normalizedEpisodeId));
                    result.addFailure(
                            recId,
                            Messages.get("error.application_core.rps.service.impl.rps_business_service_impl.26"));
                    continue;
                }
                if (isSet) {
                    SetFinalSelectionRequest delegated = new SetFinalSelectionRequest();
                    delegated.setStoryboardId(sbId);
                    delegated.setRecordId(recId);
                    delegated.setRecordType(recordType);
                    self.setFinalSelection(delegated, userId);
                } else {
                    SetFinalImageRequest oneReq = new SetFinalImageRequest();
                    oneReq.setStoryboardId(sbId);
                    oneReq.setRecordId(recId);
                    if (Objects.equals(RECORD_TYPE_IMAGE, recordType)) {
                        self.unsetFinalImage(oneReq, userId);
                    } else {
                        self.unsetFinalVideo(oneReq, userId);
                    }
                }
                result.addSuccess(recId);
            } catch (RuntimeException e) {
                log.error(
                        Messages.get(
                                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.93",
                                sbId,
                                recId,
                                isSet,
                                recordType,
                                userId,
                                e.getMessage()),
                        e);
                result.addFailure(
                        recId,
                        TaskErrorPresentation.toUserMessage(
                                e.getMessage(),
                                Messages.get("error.application_core.rps.service.impl.rps_business_service_impl.25")));
            }
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.94",
                userId,
                projectId,
                normalizedEpisodeId,
                isSet,
                recordType,
                items.size(),
                result.getSuccessIds().size(),
                result.getFailures().size()));
        return result.summarize();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void deleteGenRecord(DeleteGenRecordRequest request, Long userId) {
        RightHandStoryboard storyboard = getStoryboardWithOwnerCheck(request.getStoryboardId(), userId);

        RightHandGenRecord targetRecord = rightHandGenRecordService.getById(request.getRecordId());
        if (Objects.isNull(targetRecord)
                || !Objects.equals(DEL_FLAG_NORMAL, targetRecord.getDelFlag())
                || !Objects.equals(targetRecord.getStoryboardId(), request.getStoryboardId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.59",
                    request.getRecordId(),
                    request.getStoryboardId(),
                    Objects.nonNull(targetRecord) ? targetRecord.getDelFlag() : null));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }
        if (!Objects.equals(targetRecord.getUserId(), userId)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.60",
                    request.getRecordId(),
                    targetRecord.getUserId(),
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.2"));
        }

        boolean isFinalImage = Objects.equals(storyboard.getFinalImageId(), request.getRecordId());
        boolean isFinalVideo = Objects.equals(storyboard.getFinalVideoId(), request.getRecordId());
        if (isFinalImage || isFinalVideo) {
            LambdaUpdateWrapper<RightHandStoryboard> sbWrapper = Wrappers.lambdaUpdate();
            sbWrapper.eq(RightHandStoryboard::getId, storyboard.getId());
            if (isFinalImage) {
                sbWrapper.set(RightHandStoryboard::getFinalImageId, null);
            }
            if (isFinalVideo) {
                sbWrapper.set(RightHandStoryboard::getFinalVideoId, null);
            }
            sbWrapper.set(RightHandStoryboard::getUpdateBy, String.valueOf(userId));
            sbWrapper.set(RightHandStoryboard::getUpdateTime, DateUtils.getNowDate());
            rightHandStoryboardService.update(sbWrapper);
        }

        rightHandGenRecordService.removeById(request.getRecordId());

        String fileUrl = targetRecord.getFileUrl();
        if (StrUtil.isNotBlank(fileUrl)) {
            long refCount = rightHandGenRecordService.count(Wrappers.<RightHandGenRecord>lambdaQuery()
                    .eq(RightHandGenRecord::getFileUrl, fileUrl)
                    .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
            if (refCount > 0) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.95",
                        refCount,
                        fileUrl));
            } else {
                mediaOssCleanupService.cleanupFiles(java.util.Collections.singletonList(fileUrl));
            }
        }

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_workbench_service_impl.96",
                request.getRecordId(),
                request.getStoryboardId(),
                userId,
                isFinalImage,
                isFinalVideo));
    }
}
