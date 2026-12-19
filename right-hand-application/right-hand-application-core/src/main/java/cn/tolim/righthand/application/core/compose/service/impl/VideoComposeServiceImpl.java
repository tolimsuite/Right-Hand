package cn.tolim.righthand.application.core.compose.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.IdUtil;
import cn.hutool.core.util.NumberUtil;
import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.digest.DigestUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.domain.ComposeCommand;
import cn.tolim.righthand.application.core.compose.domain.ComposeGroup;
import cn.tolim.righthand.application.core.compose.domain.ComposePendingContext;
import cn.tolim.righthand.application.core.compose.domain.ComposeSubmitResult;
import cn.tolim.righthand.application.core.compose.domain.TimedSubtitleCue;
import cn.tolim.righthand.application.core.compose.dto.ComposeAcceptResult;
import cn.tolim.righthand.application.core.compose.dto.ComposeGroupDto;
import cn.tolim.righthand.application.core.compose.dto.ComposeStatusRequest;
import cn.tolim.righthand.application.core.compose.dto.ComposeStatusResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportResult;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportStatusRequest;
import cn.tolim.righthand.application.core.compose.dto.EpisodeExportStatusResult;
import cn.tolim.righthand.application.core.compose.dto.StoryboardComposeRequest;
import cn.tolim.righthand.application.core.compose.dto.VoiceoverParam;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineData;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSegment;
import cn.tolim.righthand.application.core.compose.dto.timeline.TimelineSubtitleItem;
import cn.tolim.righthand.application.core.compose.enums.SubtitleRecognitionStatus;
import cn.tolim.righthand.application.core.compose.service.ComposeBatchSlotCoordinator;
import cn.tolim.righthand.application.core.compose.service.ComposeBatchStore;
import cn.tolim.righthand.application.core.compose.service.CoreComposeService;
import cn.tolim.righthand.application.core.compose.service.ExportSubtitleAlignmentService;
import cn.tolim.righthand.application.core.compose.service.StoryboardVideoSelectionResolver;
import cn.tolim.righthand.application.core.compose.service.VideoComposeService;
import cn.tolim.righthand.application.core.compose.util.MaterialUrlGuard;
import cn.tolim.righthand.application.core.compose.util.SubtitleDialogueFingerprint;
import cn.tolim.righthand.application.core.compose.util.SubtitleRecognitionMediaResolver;
import cn.tolim.righthand.application.core.compose.util.SubtitleSpeakerMatcher;
import cn.tolim.righthand.application.core.compose.util.TimelineSubtitleMatcher;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.EpisodeStatusEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.enums.ProjectStatusEnum;
import cn.tolim.righthand.application.core.media.dto.MediaAudioGenerateRequest;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.media.event.MediaTaskOssPersistedEvent;
import cn.tolim.righthand.application.core.media.service.IMediaGenerationService;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicEpisode;
import cn.tolim.righthand.application.core.platform.domain.RightHandComicProject;
import cn.tolim.righthand.application.core.platform.domain.RightHandEpisodeEditor;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAudioRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandEpisodeEditorMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandGenRecordMapper;
import cn.tolim.righthand.application.core.platform.mapper.RightHandMediaTaskMapper;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicEpisodeService;
import cn.tolim.righthand.application.core.platform.service.IRightHandComicProjectService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.service.IAiModelConfigService;
import cn.tolim.righthand.application.core.step.service.ICreationStepService;
import cn.tolim.righthand.application.core.voice.util.DialogueSubtitleFormatter;
import cn.tolim.righthand.application.core.voice.util.DialogueTextSanitizer;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.SecurityUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.math.BigDecimal;
import java.math.RoundingMode;
import java.util.ArrayList;
import java.util.Date;
import java.util.HashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.transaction.support.TransactionSynchronization;
import org.springframework.transaction.support.TransactionSynchronizationManager;

@Slf4j
@Service
@RequiredArgsConstructor
public class VideoComposeServiceImpl implements VideoComposeService {

    private static final String STATUS_ACCEPTED = "ACCEPTED";

    private static final int AUDIO_SOURCE_AI = 1;

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String VOICE_STATUS_NORMAL = "0";

    private static final String COMPOSE_STATUS_VOICING = "VOICING";
    private static final String COMPOSE_STATUS_COMPOSING = "COMPOSING";
    private static final String COMPOSE_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String COMPOSE_STATUS_FAILED = "FAILED";

    private static final long VOICEOVER_STUCK_MS = 10L * 60L * 1000L;

    private static final int MAX_EXPORT_GROUPS = 500;

    private static final int MAX_VOICEOVER_STORYBOARDS = 500;

    private static final int MAX_VOICEOVER_TEXT_LENGTH = 50_000;

    private static final int MAX_URLS_PER_GROUP = 20;

    private static final int MAX_SUBTITLE_LENGTH = 500;

    private static final String SUBTITLE_LAYOUT_FINGERPRINT = "body-limit-segment-window";

    private static final int MAX_TIMELINE_JSON_LENGTH = 1_000_000;

    private final RightHandGenRecordMapper rightHandGenRecordMapper;

    private final IRightHandStoryboardService rightHandStoryboardService;

    private final RightHandAudioRecordMapper rightHandAudioRecordMapper;

    private final RightHandMediaTaskMapper rightHandMediaTaskMapper;

    private final RightHandEpisodeEditorMapper rightHandEpisodeEditorMapper;

    private final IRightHandComicProjectService rightHandComicProjectService;

    private final IRightHandComicEpisodeService rightHandComicEpisodeService;

    private final IAiModelConfigService aiModelConfigService;

    private final IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    private final IMediaGenerationService mediaGenerationService;

    private final ICreationStepService creationStepService;

    private final CoreComposeService coreComposeService;

    private final ApplicationEventPublisher applicationEventPublisher;

    private final ComposeBatchStore composeBatchStore;

    private final ComposeBatchSlotCoordinator composeBatchSlotCoordinator;

    private final BatchParentSubmissionGuard batchParentSubmissionGuard;

    private final MediaUrlResolver mediaUrlResolver;

    private final StoryboardVideoSelectionResolver storyboardVideoSelectionResolver;

    private final ExportSubtitleAlignmentService exportSubtitleAlignmentService;

    private final ThreadPoolTaskExecutor threadPoolTaskExecutor;

    private static final class VoiceoverDispatchJob {
        private final RightHandAudioRecord audioRecord;
        private final String ttsText;
        private final ResolvedSegmentVoice voice;

        VoiceoverDispatchJob(RightHandAudioRecord audioRecord, String ttsText, ResolvedSegmentVoice voice) {
            this.audioRecord = audioRecord;
            this.ttsText = ttsText;
            this.voice = voice;
        }
    }

    private static final class ResolvedSegmentVoice {
        final AiModelConfigVo modelConfig;
        final String voiceCode;
        final Long voiceLibraryId;
        final Long voiceModelId;
        final String language;
        final Integer defaultPitch;
        final String audioFormat;
        final Integer sampleRate;

        ResolvedSegmentVoice(
                AiModelConfigVo modelConfig,
                String voiceCode,
                Long voiceLibraryId,
                Long voiceModelId,
                String language,
                Integer defaultPitch,
                String audioFormat,
                Integer sampleRate) {
            this.modelConfig = modelConfig;
            this.voiceCode = voiceCode;
            this.voiceLibraryId = voiceLibraryId;
            this.voiceModelId = voiceModelId;
            this.language = language;
            this.defaultPitch = defaultPitch;
            this.audioFormat = audioFormat;
            this.sampleRate = sampleRate;
        }
    }

    private record VoiceoverScope(Long projectId, Long episodeId) {}

    @Override
    @Transactional(rollbackFor = Exception.class)
    public ComposeAcceptResult composeWithVoiceover(StoryboardComposeRequest request) {
        if (Objects.isNull(request)
                || CollectionUtil.isEmpty(request.getStoryboardIds())
                || Objects.isNull(request.getVoiceover())) {
            log.error("接口1 入参非法: storyboardIds/voiceover 为空");
            throw new ServiceException("参数有误");
        }
        if (request.getStoryboardIds().size() > MAX_VOICEOVER_STORYBOARDS) {
            log.info("接口1 分镜数超上限, size={}, max={}", request.getStoryboardIds().size(), MAX_VOICEOVER_STORYBOARDS);
            throw new ServiceException("分镜过多");
        }
        if (!ComposeConstants.isValidResolution(request.getResolution())) {
            log.info("接口1 分辨率档非法, resolution={}", request.getResolution());
            throw new ServiceException("分辨率无效");
        }
        VoiceoverParam voiceover = request.getVoiceover();
        Map<Long, ResolvedSegmentVoice> voiceCache = new java.util.HashMap<>();
        ResolvedSegmentVoice defaultVoice = resolveDefaultVoice(voiceover, voiceCache);
        Long userId = SecurityUtils.getUserId();

        String composeBatchId = "cb_" + IdUtil.fastSimpleUUID();
        List<Long> storyboardIds = request.getStoryboardIds();
        List<String> ttsTexts = Objects.isNull(voiceover.getTtsTexts()) ? new ArrayList<>() : voiceover.getTtsTexts();

        List<Long> audioRecordIds = new ArrayList<>();
        List<ComposePendingContext.Item> items = new ArrayList<>();
        List<VoiceoverDispatchJob> dispatchJobs = new ArrayList<>();

        List<RightHandGenRecord> genRecords = loadSelectedStoryboardVideos(storyboardIds, userId);
        VoiceoverScope scope = resolveVoiceoverScope(request, storyboardIds, genRecords);
        creationStepService.checkStepUnlocked(
                scope.projectId(), scope.episodeId(), userId, CreationStepEnum.AUDIO.getValue());
        BatchTaskSlotReservation slotReservation =
                composeBatchSlotCoordinator.acquireVoiceover(scope.projectId(), scope.episodeId(), composeBatchId);
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCompletion(int status) {
                    if (status != TransactionSynchronization.STATUS_COMMITTED) {
                        composeBatchSlotCoordinator.abortVoiceover(composeBatchId, slotReservation);
                    }
                }
            });
        }

        for (int i = 0; i < storyboardIds.size(); i++) {
            RightHandGenRecord genRecord = genRecords.get(i);
            String ttsText = i < ttsTexts.size() ? DialogueTextSanitizer.sanitize(ttsTexts.get(i)) : null;

            ComposePendingContext.Item item = new ComposePendingContext.Item();
            item.setVideoUrl(mediaUrlResolver.toFullUrl(genRecord.getFileUrl()));
            item.setVideoDuration(
                    Objects.isNull(genRecord.getVideoDuration())
                            ? null
                            : genRecord.getVideoDuration().doubleValue());

            if (StrUtil.isNotBlank(ttsText)) {
                ResolvedSegmentVoice segmentVoice = resolveSegmentVoice(voiceover, i, defaultVoice, voiceCache);
                if (Objects.isNull(segmentVoice)) {
                    log.error("接口1 段级音色缺失, batchId={}, index={}", composeBatchId, i);
                    throw new ServiceException("音色不可用");
                }
                validateVoiceoverText(ttsText, segmentVoice);
                RightHandAudioRecord audioRecord =
                        buildAudioRecord(scope, genRecord, segmentVoice, ttsText, userId, composeBatchId);
                rightHandAudioRecordMapper.insert(audioRecord);
                dispatchJobs.add(new VoiceoverDispatchJob(audioRecord, ttsText, segmentVoice));
                audioRecordIds.add(audioRecord.getId());
                item.setAudioRecordId(audioRecord.getId());
            }
            items.add(item);
        }

        if (audioRecordIds.isEmpty()) {
            log.error("接口1 无有效配音文本, batchId={}", composeBatchId);
            throw new ServiceException("请填写配音");
        }

        ComposePendingContext context = new ComposePendingContext();
        context.setComposeBatchId(composeBatchId);
        context.setUserId(userId);
        context.setProjectId(scope.projectId());
        context.setEpisodeId(scope.episodeId());
        context.setResolution(request.getResolution());
        context.setAlignStrategy(ComposeConstants.ALIGN_STRATEGY_AUDIO);
        context.setItems(items);
        composeBatchStore.saveContext(context);

        registerVoiceoverDispatch(dispatchJobs, userId);

        log.info(
                "接口1 一键配音受理, batchId={}, storyboards={}, audios={}",
                composeBatchId,
                storyboardIds.size(),
                audioRecordIds.size());

        ComposeAcceptResult result = new ComposeAcceptResult();
        result.setComposeBatchId(composeBatchId);
        result.setAudioRecordIds(audioRecordIds);
        result.setStatus(STATUS_ACCEPTED);
        return result;
    }

    private List<RightHandGenRecord> loadSelectedStoryboardVideos(List<Long> storyboardIds, Long userId) {
        for (Long storyboardId : storyboardIds) {
            if (Objects.isNull(storyboardId)) {
                log.error("接口1 分镜ID为空, userId={}", userId);
                throw new ServiceException("参数有误");
            }
        }
        Set<Long> distinctIds = new LinkedHashSet<>(storyboardIds);
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId, RightHandStoryboard::getUserId,
                                RightHandStoryboard::getFinalVideoId, RightHandStoryboard::getDelFlag)
                        .in(RightHandStoryboard::getId, distinctIds)
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        if (storyboards.size() != distinctIds.size()) {
            log.error("接口1 分镜缺失或越权, storyboardIds={}, userId={}", distinctIds, userId);
            throw new ServiceException("分镜不存在");
        }
        Set<Long> finalVideoIds = new LinkedHashSet<>();
        Map<Long, Long> finalVideoIdByStoryboardId = new java.util.HashMap<>();
        for (RightHandStoryboard storyboard : storyboards) {
            if (Objects.nonNull(storyboard.getFinalVideoId())) {
                finalVideoIds.add(storyboard.getFinalVideoId());
                finalVideoIdByStoryboardId.put(storyboard.getId(), storyboard.getFinalVideoId());
            }
        }
        Map<Long, RightHandGenRecord> recordById = new java.util.HashMap<>();
        if (CollectionUtil.isNotEmpty(finalVideoIds)) {
            List<RightHandGenRecord> records =
                    rightHandGenRecordMapper.selectList(Wrappers.<RightHandGenRecord>lambdaQuery()
                            .select(
                                    RightHandGenRecord::getId,
                                    RightHandGenRecord::getStoryboardId,
                                    RightHandGenRecord::getProjectId,
                                    RightHandGenRecord::getEpisodeId,
                                    RightHandGenRecord::getGenType,
                                    RightHandGenRecord::getFileUrl,
                                    RightHandGenRecord::getVideoDuration)
                            .in(RightHandGenRecord::getId, finalVideoIds)
                            .eq(RightHandGenRecord::getUserId, userId)
                            .in(RightHandGenRecord::getGenType, GenTypeEnum.originalVideoValues())
                            .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
            for (RightHandGenRecord record : records) {
                if (StrUtil.isNotBlank(record.getFileUrl())) {
                    recordById.put(record.getId(), record);
                }
            }
        }
        List<RightHandGenRecord> result = new ArrayList<>(storyboardIds.size());
        for (Long storyboardId : storyboardIds) {
            Long finalVideoId = finalVideoIdByStoryboardId.get(storyboardId);
            RightHandGenRecord record = Objects.isNull(finalVideoId) ? null : recordById.get(finalVideoId);
            if (Objects.isNull(record)) {
                log.error(
                        "接口1 分镜未选中视频, storyboardId={}, finalVideoId={}, userId={}", storyboardId, finalVideoId, userId);
                throw new ServiceException("请先选择视频");
            }
            if (!Objects.equals(storyboardId, record.getStoryboardId())) {
                log.error(
                        "接口1 分镜视频归属异常, storyboardId={}, videoRecordId={}, recordStoryboardId={}",
                        storyboardId,
                        record.getId(),
                        record.getStoryboardId());
                throw new ServiceException("视频归属异常");
            }
            if (Objects.isNull(record.getVideoDuration()) || record.getVideoDuration() <= 0) {
                log.info("接口1 分镜视频时长缺失, storyboardId={}, videoRecordId={}", storyboardId, record.getId());
                throw new ServiceException("视频时长缺失");
            }
            result.add(record);
        }
        return result;
    }

    private VoiceoverScope resolveVoiceoverScope(
            StoryboardComposeRequest request, List<Long> storyboardIds, List<RightHandGenRecord> genRecords) {
        if (CollectionUtil.isEmpty(genRecords)) {
            log.error("接口1 无有效分镜视频, storyboardIds={}", storyboardIds);
            throw new ServiceException("请先选择视频");
        }
        RightHandGenRecord first = genRecords.get(0);
        Long projectId = first.getProjectId();
        Long episodeId = first.getEpisodeId();
        if (Objects.isNull(projectId) || Objects.isNull(episodeId)) {
            log.error("接口1 分镜视频缺少业务归属, videoRecordId={}", first.getId());
            throw new ServiceException("视频归属异常");
        }
        for (RightHandGenRecord record : genRecords) {
            if (!Objects.equals(projectId, record.getProjectId())
                    || !Objects.equals(episodeId, record.getEpisodeId())) {
                log.info("接口1 禁止跨项目剧集合成, storyboardIds={}", storyboardIds);
                throw new ServiceException("分镜归属不一致");
            }
        }
        if (Objects.nonNull(request.getProjectId()) && !Objects.equals(projectId, request.getProjectId())) {
            log.info("接口1 projectId 与分镜不一致, request={}, actual={}", request.getProjectId(), projectId);
            throw new ServiceException("项目归属错误");
        }
        if (Objects.nonNull(request.getEpisodeId()) && !Objects.equals(episodeId, request.getEpisodeId())) {
            log.info("接口1 episodeId 与分镜不一致, request={}, actual={}", request.getEpisodeId(), episodeId);
            throw new ServiceException("剧集归属错误");
        }
        return new VoiceoverScope(projectId, episodeId);
    }

    @Override
    public EpisodeExportResult exportEpisode(EpisodeExportRequest request) {
        if (Objects.isNull(request) || CollectionUtil.isEmpty(request.getGroups())) {
            log.error("接口2 入参非法: request/groups 为空");
            throw new ServiceException("参数有误");
        }
        if (request.getGroups().size() > MAX_EXPORT_GROUPS) {
            log.info("接口2 分组数超上限, groups={}, max={}", request.getGroups().size(), MAX_EXPORT_GROUPS);
            throw new ServiceException("分组过多");
        }
        if (!ComposeConstants.isValidResolution(request.getResolution())) {
            log.info("接口2 分辨率档非法, resolution={}", request.getResolution());
            throw new ServiceException("分辨率无效");
        }
        if (StrUtil.isNotBlank(request.getTimelineJson())
                && request.getTimelineJson().length() > MAX_TIMELINE_JSON_LENGTH) {
            log.info("接口2 工程报文超长, length={}, max={}", request.getTimelineJson().length(), MAX_TIMELINE_JSON_LENGTH);
            throw new ServiceException("工程报文过大");
        }
        validateExportGroups(request.getGroups());
        validateRequestTimeline(request.getTimelineJson(), request.getGroups());
        rejectForbiddenUrl(request.getGlobalBgmUrl(), ComposeConstants.MATERIAL_LABEL_BGM, -1);
        Long userId = SecurityUtils.getUserId();
        RightHandEpisodeEditor editor = resolveEditor(request, userId);
        if (!composeBatchStore.tryExportLock(editor.getId())) {
            log.info("接口2 导出受理锁竞争失败, episodeEditorId={}, userId={}", editor.getId(), userId);
            RightHandEpisodeEditor currentEditor = reloadEditorInLock(editor.getId());
            EpisodeExportResult inFlight = resolveInFlightExport(currentEditor);
            if (Objects.nonNull(inFlight)) {
                throw new ServiceException("任务执行中，请先停止");
            }
            throw new ServiceException("任务执行中，请先停止");
        }
        BatchTaskSlotReservation exportReservation = null;
        boolean keepExportReservation = false;
        try {
            RightHandEpisodeEditor freshEditor = reloadEditorInLock(editor.getId());
            EpisodeExportResult inFlight = resolveInFlightExport(freshEditor);
            if (Objects.nonNull(inFlight)) {
                throw new ServiceException("任务执行中，请先停止");
            }
            boolean clientGroupBatchHasSubtitle = hasAnyGroupSubtitle(request.getGroups());
            Map<Long, RightHandGenRecord> selectedVideos =
                    synchronizeExportGroupVideos(request.getGroups(), freshEditor, userId);
            normalizeComposeGroupAudio(
                    request.getGroups(), userId, freshEditor.getProjectId(), freshEditor.getEpisodeId());
            exportReservation =
                    composeBatchSlotCoordinator.acquireExport(freshEditor.getProjectId(), freshEditor.getEpisodeId());
            EpisodeExportResult result = doExportEpisode(
                    request, freshEditor, userId, selectedVideos, clientGroupBatchHasSubtitle, exportReservation);
            keepExportReservation = Objects.equals(ComposeConstants.EXPORT_STATUS_COMPOSING, result.getExportStatus());
            return result;
        } finally {
            if (Objects.nonNull(exportReservation) && !keepExportReservation) {
                composeBatchSlotCoordinator.abortExport(editor.getId(), exportReservation);
            }
            composeBatchStore.unlockExport(editor.getId());
        }
    }

    private RightHandEpisodeEditor reloadEditorInLock(Long episodeEditorId) {
        RightHandEpisodeEditor fresh =
                rightHandEpisodeEditorMapper.selectOne(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(
                                RightHandEpisodeEditor::getId,
                                RightHandEpisodeEditor::getUserId,
                                RightHandEpisodeEditor::getProjectId,
                                RightHandEpisodeEditor::getEpisodeId,
                                RightHandEpisodeEditor::getExportStatus,
                                RightHandEpisodeEditor::getExportTaskId,
                                RightHandEpisodeEditor::getFinalVideoUrl,
                                RightHandEpisodeEditor::getPendingVideoUrl,
                                RightHandEpisodeEditor::getExportFingerprint,
                                RightHandEpisodeEditor::getUpdateTime,
                                RightHandEpisodeEditor::getDelFlag)
                        .eq(RightHandEpisodeEditor::getId, episodeEditorId)
                        .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"));
        if (Objects.isNull(fresh)) {
            log.error("接口2 锁内重读剪辑记录缺失, episodeEditorId={}", episodeEditorId);
            throw new ServiceException("记录不存在");
        }
        return fresh;
    }

    private EpisodeExportResult doExportEpisode(
            EpisodeExportRequest request,
            RightHandEpisodeEditor editor,
            Long userId,
            Map<Long, RightHandGenRecord> selectedVideos,
            boolean clientGroupBatchHasSubtitle,
            BatchTaskSlotReservation exportReservation) {
        TimelineSubtitleContext subtitleContext = applyTimelineSubtitles(request, editor, selectedVideos);
        int storyboardSubtitleCount = backfillStoryboardSubtitlesWhenClientBatchEmpty(
                request.getGroups(),
                subtitleContext.matchedSegments(),
                subtitleContext.timeline(),
                editor,
                userId,
                clientGroupBatchHasSubtitle);
        if (storyboardSubtitleCount > 0) {
            refreshTimelineJson(request, subtitleContext.timeline());
        }

        int rematchedCueCount = rematchExistingAsrCueSpeakers(request.getGroups(), subtitleContext.matchedSegments());
        if (rematchedCueCount > 0) {
            refreshTimelineJson(request, subtitleContext.timeline());
        }

        boolean automaticSubtitleEnabled = exportSubtitleAlignmentService.isEnabled();
        int alignmentTotal = automaticSubtitleEnabled
                ? exportSubtitleAlignmentService.countRequired(
                        request.getGroups(), subtitleContext.matchedSegments(), selectedVideos)
                : 0;
        if (automaticSubtitleEnabled) {
            refreshTimelineJson(request, subtitleContext.timeline());
        }
        boolean exportStarted = alignmentTotal > 0;
        String exportRunToken = null;
        if (exportStarted) {
            exportRunToken = markExportComposing(request, editor, userId);
            String activeRunToken = exportRunToken;
            try {
                composeBatchSlotCoordinator.bindExport(editor.getId(), exportReservation);
                exportSubtitleAlignmentService.align(
                        request.getGroups(),
                        subtitleContext.matchedSegments(),
                        selectedVideos,
                        (completed, total) -> updateSubtitleProgress(editor.getId(), activeRunToken, completed, total),
                        () -> checkpointGeneratedTimeline(
                                request, subtitleContext.timeline(), editor.getId(), activeRunToken, userId),
                        () -> updateExportHeartbeat(editor.getId(), activeRunToken),
                        providerCall ->
                                batchParentSubmissionGuard.execute(exportSubmissionScope(editor.getId()), () -> {
                                    requireExportSubmissionActive(editor.getId(), activeRunToken);
                                    return providerCall.get();
                                }));
            } catch (Exception alignmentEx) {
                writeAcceptFailed(editor.getId(), activeRunToken, resolveShortError(alignmentEx));
                throw alignmentEx;
            }
        }

        RightHandComicProject project = rightHandComicProjectService.getById(editor.getProjectId());
        String aspectRatio = project == null ? null : StrUtil.trimToNull(project.getAspectRatio());
        String fingerprint = computeExportFingerprint(request, aspectRatio);
        String latestVideoUrl = StrUtil.isNotBlank(editor.getPendingVideoUrl())
                ? editor.getPendingVideoUrl()
                : editor.getFinalVideoUrl();
        if (!Boolean.TRUE.equals(request.getForceRecompose())
                && Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_SUCCESS)
                && StrUtil.isNotBlank(latestVideoUrl)
                && Objects.equals(fingerprint, editor.getExportFingerprint())) {
            restoreReusedExport(request, editor, userId, exportStarted, exportRunToken);
            log.info("接口2 素材未变复用已有成片, episodeEditorId={}, fingerprint={}", editor.getId(), fingerprint);
            EpisodeExportResult reusedResult = new EpisodeExportResult();
            reusedResult.setEpisodeEditorId(editor.getId());
            reusedResult.setExportTaskId(editor.getExportTaskId());
            reusedResult.setExportStatus(ComposeConstants.EXPORT_STATUS_SUCCESS);
            reusedResult.setReused(true);
            reusedResult.setFinalVideoUrl(latestVideoUrl);
            return reusedResult;
        }
        assertContentNotAuditing(editor);

        if (!exportStarted) {
            exportRunToken = markExportComposing(request, editor, userId);
        }

        ComposeCommand command;
        ComposeSubmitResult submitResult;
        try {
            if (!exportStarted) {
                composeBatchSlotCoordinator.bindExport(editor.getId(), exportReservation);
            }
            command = buildExportCommand(request, editor, userId, aspectRatio);
            String activeRunToken = exportRunToken;
            submitResult = batchParentSubmissionGuard.execute(exportSubmissionScope(editor.getId()), () -> {
                requireExportSubmissionActive(editor.getId(), activeRunToken);
                return coreComposeService.compose(command);
            });
        } catch (Exception composeEx) {
            writeAcceptFailed(editor.getId(), exportRunToken, resolveShortError(composeEx));
            throw composeEx;
        }

        String exportTaskId = String.valueOf(submitResult.getMediaTaskId());
        LambdaUpdateWrapper<RightHandEpisodeEditor> taskIdUpdate = new LambdaUpdateWrapper<>();
        taskIdUpdate.eq(RightHandEpisodeEditor::getId, editor.getId());
        taskIdUpdate.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        taskIdUpdate.eq(RightHandEpisodeEditor::getExportTaskId, exportRunToken);
        taskIdUpdate.set(RightHandEpisodeEditor::getExportTaskId, exportTaskId);
        taskIdUpdate.set(RightHandEpisodeEditor::getExportFingerprint, fingerprint);
        taskIdUpdate.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        taskIdUpdate.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
        int linked = rightHandEpisodeEditorMapper.update(null, taskIdUpdate);
        if (linked != 1) {
            log.error(
                    "接口2 合成任务绑定失败, episodeEditorId={}, mediaTaskId={}, runToken={}",
                    editor.getId(),
                    submitResult.getMediaTaskId(),
                    exportRunToken);
            writeAcceptFailed(editor.getId(), exportRunToken, "导出状态失效");
            throw new ServiceException("导出状态失效");
        }

        log.info("接口2 导出受理, episodeEditorId={}, mediaTaskId={}", editor.getId(), submitResult.getMediaTaskId());

        EpisodeExportResult result = new EpisodeExportResult();
        result.setEpisodeEditorId(editor.getId());
        result.setExportTaskId(exportTaskId);
        result.setExportStatus(ComposeConstants.EXPORT_STATUS_COMPOSING);
        result.setReused(false);
        return result;
    }

    private void restoreReusedExport(
            EpisodeExportRequest request,
            RightHandEpisodeEditor editor,
            Long userId,
            boolean exportStarted,
            String exportRunToken) {
        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, editor.getId());
        if (exportStarted) {
            update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
            update.eq(RightHandEpisodeEditor::getExportTaskId, exportRunToken);
            update.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_SUCCESS);
            update.set(RightHandEpisodeEditor::getExportProgress, 100);
            update.set(RightHandEpisodeEditor::getExportTaskId, editor.getExportTaskId());
            update.set(RightHandEpisodeEditor::getErrorMsg, null);
        }
        if (StrUtil.isNotBlank(request.getTimelineJson())) {
            update.set(RightHandEpisodeEditor::getTimelineJson, request.getTimelineJson());
        }
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        update.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
        int updated = rightHandEpisodeEditorMapper.update(null, update);
        if (updated != 1) {
            log.error("接口2 复用成片状态恢复失败, episodeEditorId={}, runToken={}", editor.getId(), exportRunToken);
            throw new ServiceException("导出状态失效");
        }
    }

    private void assertContentNotAuditing(RightHandEpisodeEditor editor) {
        if (Objects.equals(editor.getEpisodeId(), 0L)) {
            RightHandComicProject project =
                    rightHandComicProjectService.getOne(Wrappers.<RightHandComicProject>lambdaQuery()
                            .select(RightHandComicProject::getId, RightHandComicProject::getStatus)
                            .eq(RightHandComicProject::getId, editor.getProjectId())
                            .eq(RightHandComicProject::getDelFlag, DEL_FLAG_NORMAL)
                            .last("LIMIT 1"));
            if (Objects.nonNull(project)
                    && Objects.equals(project.getStatus(), ProjectStatusEnum.AUDITING.getValue())) {
                log.info("接口2 审核中拒绝变更电影候选视频, projectId={}", editor.getProjectId());
                throw new ServiceException("内容审核中");
            }
            return;
        }
        RightHandComicEpisode episode =
                rightHandComicEpisodeService.getOne(Wrappers.<RightHandComicEpisode>lambdaQuery()
                        .select(RightHandComicEpisode::getId, RightHandComicEpisode::getStatus)
                        .eq(RightHandComicEpisode::getId, editor.getEpisodeId())
                        .eq(RightHandComicEpisode::getDelFlag, DEL_FLAG_NORMAL)
                        .last("LIMIT 1"));
        if (Objects.nonNull(episode) && Objects.equals(episode.getStatus(), EpisodeStatusEnum.AUDITING.getValue())) {
            log.info("接口2 审核中拒绝变更剧集候选视频, episodeId={}", editor.getEpisodeId());
            throw new ServiceException("内容审核中");
        }
    }

    private String markExportComposing(EpisodeExportRequest request, RightHandEpisodeEditor editor, Long userId) {
        String runToken = "ACCEPT_" + IdUtil.fastSimpleUUID();
        LambdaUpdateWrapper<RightHandEpisodeEditor> editorUpdate = new LambdaUpdateWrapper<>();
        editorUpdate.eq(RightHandEpisodeEditor::getId, editor.getId());
        if (Objects.nonNull(editor.getUpdateTime())) {
            editorUpdate.eq(RightHandEpisodeEditor::getUpdateTime, editor.getUpdateTime());
        }
        editorUpdate.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        editorUpdate.set(RightHandEpisodeEditor::getExportProgress, 0);
        editorUpdate.set(RightHandEpisodeEditor::getExportTaskId, runToken);
        editorUpdate.set(RightHandEpisodeEditor::getErrorMsg, null);
        if (StrUtil.isNotBlank(request.getTimelineJson())) {
            editorUpdate.set(RightHandEpisodeEditor::getTimelineJson, request.getTimelineJson());
        }
        editorUpdate.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        editorUpdate.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
        int updated = rightHandEpisodeEditorMapper.update(null, editorUpdate);
        if (updated != 1) {
            log.info("接口2 工程已被并发修改, episodeEditorId={}, expectedUpdateTime={}", editor.getId(), editor.getUpdateTime());
            throw new ServiceException("工程已被修改");
        }
        return runToken;
    }

    private void updateSubtitleProgress(Long episodeEditorId, String runToken, int completed, int total) {
        if (total <= 0) {
            return;
        }
        int progress = Math.max(1, Math.min(20, (int) Math.floor(completed * 20D / total)));
        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, episodeEditorId);
        update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        update.eq(RightHandEpisodeEditor::getExportTaskId, runToken);
        update.and(wrapper -> wrapper.isNull(RightHandEpisodeEditor::getExportProgress)
                .or()
                .lt(RightHandEpisodeEditor::getExportProgress, progress));
        update.set(RightHandEpisodeEditor::getExportProgress, progress);
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        rightHandEpisodeEditorMapper.update(null, update);
    }

    private void refreshTimelineJson(EpisodeExportRequest request, TimelineData timeline) {
        if (Objects.isNull(timeline)) {
            return;
        }
        String timelineJson = JSON.toJSONString(timeline);
        if (timelineJson.length() > MAX_TIMELINE_JSON_LENGTH) {
            log.error("接口2 字幕工程报文超长, length={}, max={}", timelineJson.length(), MAX_TIMELINE_JSON_LENGTH);
            throw new ServiceException("工程报文过大");
        }
        request.setTimelineJson(timelineJson);
    }

    private void persistGeneratedTimeline(Long episodeEditorId, String runToken, String timelineJson, Long userId) {
        if (StrUtil.isBlank(timelineJson)) {
            return;
        }
        LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandEpisodeEditor::getId, episodeEditorId);
        update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        update.eq(RightHandEpisodeEditor::getExportTaskId, runToken);
        update.set(RightHandEpisodeEditor::getTimelineJson, timelineJson);
        update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        update.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
        int updated = rightHandEpisodeEditorMapper.update(null, update);
        if (updated != 1) {
            log.error("接口2 字幕检查点写入失效, episodeEditorId={}, runToken={}", episodeEditorId, runToken);
            throw new ServiceException("导出状态失效");
        }
    }

    private void checkpointGeneratedTimeline(
            EpisodeExportRequest request, TimelineData timeline, Long episodeEditorId, String runToken, Long userId) {
        refreshTimelineJson(request, timeline);
        persistGeneratedTimeline(episodeEditorId, runToken, request.getTimelineJson(), userId);
    }

    private void updateExportHeartbeat(Long episodeEditorId, String runToken) {
        try {
            LambdaUpdateWrapper<RightHandEpisodeEditor> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandEpisodeEditor::getId, episodeEditorId);
            update.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
            update.eq(RightHandEpisodeEditor::getExportTaskId, runToken);
            update.set(RightHandEpisodeEditor::getUpdateTime, new Date());
            rightHandEpisodeEditorMapper.update(null, update);
        } catch (Exception ex) {
            log.warn("接口2 字幕识别心跳失败, episodeEditorId={}", episodeEditorId, ex);
        }
    }

    private void writeAcceptFailed(Long episodeEditorId, String runToken, String errorMsg) {
        try {
            LambdaUpdateWrapper<RightHandEpisodeEditor> failUpdate = new LambdaUpdateWrapper<>();
            failUpdate.eq(RightHandEpisodeEditor::getId, episodeEditorId);
            failUpdate.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
            failUpdate.eq(RightHandEpisodeEditor::getExportTaskId, runToken);
            failUpdate.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_FAILED);
            failUpdate.set(RightHandEpisodeEditor::getErrorMsg, errorMsg);
            failUpdate.set(RightHandEpisodeEditor::getUpdateTime, new Date());
            int updated = rightHandEpisodeEditorMapper.update(null, failUpdate);
            if (updated == 1) {
                composeBatchSlotCoordinator.releaseExport(episodeEditorId, runToken);
            }
        } catch (Exception writeEx) {
            log.error("接口2 受理失败补偿回写异常, episodeEditorId={}", episodeEditorId, writeEx);
        }
    }

    private String resolveShortError(Exception ex) {
        String message = ex.getMessage();
        boolean bizError = ex instanceof ServiceException
                || (ex.getClass() == RuntimeException.class && StrUtil.isNotBlank(message));
        return bizError && StrUtil.isNotBlank(message) ? message : "合成失败";
    }

    private void rejectForbiddenUrl(String url, String label, int groupIndex) {
        if (MaterialUrlGuard.isForbidden(url)) {
            log.error("合成素材地址结构非法, groupIndex={}, label={}, url={}", groupIndex, label, url);
            throw new ServiceException(label + "异常");
        }
    }

    private String computeExportFingerprint(EpisodeExportRequest request, String aspectRatio) {
        StringBuilder raw = new StringBuilder("compose");
        raw.append("|SL:").append(SUBTITLE_LAYOUT_FINGERPRINT);
        raw.append("|R:")
                .append(
                        StrUtil.isBlank(request.getResolution())
                                ? "FHD"
                                : request.getResolution().trim().toUpperCase());
        if (StrUtil.isNotBlank(aspectRatio)) {
            raw.append("|AR:").append(aspectRatio);
        }
        raw.append("|GB:").append(normalizeFingerprintUrl(request.getGlobalBgmUrl()));
        for (ComposeGroupDto group : request.getGroups()) {
            raw.append("|G|SID:").append(group.getStoryboardId());
            appendUrlList(raw, group.getVideoUrls());
            appendDurationList(raw, group.getVideoDurations());
            appendUrlList(raw, group.getAudioUrls());
            appendDurationList(raw, group.getAudioDurations());
            raw.append("|S:")
                    .append(
                            StrUtil.isBlank(group.getSubtitle())
                                    ? ""
                                    : group.getSubtitle().trim());
            raw.append("|SC:")
                    .append(
                            CollectionUtil.isEmpty(group.getSubtitleCues())
                                    ? ""
                                    : JSON.toJSONString(group.getSubtitleCues()));
            raw.append("|B:").append(normalizeFingerprintUrl(group.getBgmUrl()));
        }
        return DigestUtil.sha256Hex(raw.toString());
    }

    private String normalizeFingerprintUrl(String url) {
        if (StrUtil.isBlank(url)) {
            return "";
        }
        String relative = mediaUrlResolver.toRelativePath(url.trim());
        return StrUtil.isBlank(relative) ? url.trim() : relative;
    }

    private void appendUrlList(StringBuilder raw, List<String> urls) {
        raw.append("|U:");
        if (CollectionUtil.isEmpty(urls)) {
            return;
        }
        for (String url : urls) {
            raw.append(normalizeFingerprintUrl(url)).append(',');
        }
    }

    private void appendDurationList(StringBuilder raw, List<Double> durations) {
        raw.append("|D:");
        if (CollectionUtil.isEmpty(durations)) {
            return;
        }
        for (Double duration : durations) {
            if (Objects.isNull(duration)) {
                raw.append('-');
            } else {
                raw.append(BigDecimal.valueOf(duration)
                        .setScale(3, RoundingMode.HALF_UP)
                        .stripTrailingZeros()
                        .toPlainString());
            }
            raw.append(',');
        }
    }

    @Override
    public EpisodeExportStatusResult queryExportStatus(EpisodeExportStatusRequest request) {
        if (Objects.isNull(request)
                || (Objects.isNull(request.getEpisodeEditorId())
                        && (Objects.isNull(request.getProjectId()) || Objects.isNull(request.getEpisodeId())))) {
            log.error("接口2 进度查询入参非法: episodeEditorId 与 projectId+episodeId 均为空");
            throw new ServiceException("参数有误");
        }
        Long userId = SecurityUtils.getUserId();
        LambdaQueryWrapper<RightHandEpisodeEditor> wrapper = new LambdaQueryWrapper<>();
        wrapper.select(
                RightHandEpisodeEditor::getId,
                RightHandEpisodeEditor::getProjectId,
                RightHandEpisodeEditor::getEpisodeId,
                RightHandEpisodeEditor::getExportStatus,
                RightHandEpisodeEditor::getExportProgress,
                RightHandEpisodeEditor::getFinalVideoUrl,
                RightHandEpisodeEditor::getPendingVideoUrl,
                RightHandEpisodeEditor::getCoverUrl,
                RightHandEpisodeEditor::getErrorMsg,
                RightHandEpisodeEditor::getExportTaskId,
                RightHandEpisodeEditor::getUpdateTime);
        wrapper.eq(RightHandEpisodeEditor::getUserId, userId);
        wrapper.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        if (Objects.nonNull(request.getEpisodeEditorId())) {
            wrapper.eq(RightHandEpisodeEditor::getId, request.getEpisodeEditorId());
        } else {
            wrapper.eq(RightHandEpisodeEditor::getProjectId, request.getProjectId());
            wrapper.eq(RightHandEpisodeEditor::getEpisodeId, request.getEpisodeId());
        }
        wrapper.orderByDesc(RightHandEpisodeEditor::getId);
        wrapper.last("LIMIT 1");
        RightHandEpisodeEditor editor = rightHandEpisodeEditorMapper.selectOne(wrapper);
        if (Objects.isNull(editor)) {
            log.info(
                    "接口2 进度查询未命中记录, editorId={}, projectId={}, episodeId={}, userId={}",
                    request.getEpisodeEditorId(),
                    request.getProjectId(),
                    request.getEpisodeId(),
                    userId);
            throw new ServiceException("记录不存在");
        }
        editor = selfHealStuckExport(editor, wrapper);

        EpisodeExportStatusResult result = new EpisodeExportStatusResult();
        result.setEpisodeEditorId(editor.getId());
        result.setProjectId(editor.getProjectId());
        result.setEpisodeId(editor.getEpisodeId());
        result.setExportStatus(editor.getExportStatus());
        result.setExportProgress(editor.getExportProgress());
        result.setFinalVideoUrl(editor.getFinalVideoUrl());
        result.setCoverUrl(editor.getCoverUrl());
        result.setErrorMsg(editor.getErrorMsg());
        result.setExportTaskId(NumberUtil.isLong(editor.getExportTaskId()) ? editor.getExportTaskId() : null);
        result.setPendingVideoUrl(editor.getPendingVideoUrl());
        result.setNeedReaudit(StrUtil.isNotBlank(editor.getPendingVideoUrl()));
        return result;
    }

    private RightHandEpisodeEditor selfHealStuckExport(
            RightHandEpisodeEditor editor, LambdaQueryWrapper<RightHandEpisodeEditor> wrapper) {
        if (!Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_COMPOSING)) {
            return editor;
        }
        if (StrUtil.isBlank(editor.getExportTaskId()) || !NumberUtil.isLong(editor.getExportTaskId())) {
            Date updateTime = editor.getUpdateTime();
            if (Objects.isNull(updateTime)
                    || System.currentTimeMillis() - updateTime.getTime() < EXPORT_ACCEPTING_GRACE_MS) {
                return editor;
            }
            try {
                LambdaUpdateWrapper<RightHandEpisodeEditor> interruptedUpdate = new LambdaUpdateWrapper<>();
                interruptedUpdate.eq(RightHandEpisodeEditor::getId, editor.getId());
                interruptedUpdate.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
                interruptedUpdate.eq(RightHandEpisodeEditor::getExportTaskId, editor.getExportTaskId());
                interruptedUpdate.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_FAILED);
                interruptedUpdate.set(RightHandEpisodeEditor::getErrorMsg, "导出已中断");
                interruptedUpdate.set(RightHandEpisodeEditor::getUpdateTime, new Date());
                int updated = rightHandEpisodeEditorMapper.update(null, interruptedUpdate);
                if (updated == 1) {
                    composeBatchSlotCoordinator.releaseExport(editor.getId(), editor.getExportTaskId());
                }
                RightHandEpisodeEditor refreshed = rightHandEpisodeEditorMapper.selectOne(wrapper);
                log.info("接口2 同步受理卡单已自愈, episodeEditorId={}", editor.getId());
                return Objects.nonNull(refreshed) ? refreshed : editor;
            } catch (Exception ex) {
                log.error("接口2 同步受理卡单自愈异常, episodeEditorId={}", editor.getId(), ex);
                return editor;
            }
        }
        try {
            RightHandMediaTask task = rightHandMediaTaskMapper.selectOne(new LambdaQueryWrapper<RightHandMediaTask>()
                    .select(
                            RightHandMediaTask::getId,
                            RightHandMediaTask::getStatus,
                            RightHandMediaTask::getOssUrl,
                            RightHandMediaTask::getErrorMessage,
                            RightHandMediaTask::getErrorDetailJson,
                            RightHandMediaTask::getUserId)
                    .eq(RightHandMediaTask::getId, Long.parseLong(editor.getExportTaskId()))
                    .last("LIMIT 1"));
            if (Objects.isNull(task)) {
                return editor;
            }
            if (MediaTaskStatus.SUCCEEDED.name().equals(task.getStatus()) && StrUtil.isNotBlank(task.getOssUrl())) {
                applicationEventPublisher.publishEvent(
                        new MediaTaskOssPersistedEvent(this, task.getId(), task.getUserId()));
                log.info("接口2 导出卡单自愈成功, episodeEditorId={}, taskId={}", editor.getId(), task.getId());
            } else if (MediaTaskStatus.FAILED.name().equals(task.getStatus())) {
                LambdaUpdateWrapper<RightHandEpisodeEditor> failUpdate = new LambdaUpdateWrapper<>();
                failUpdate.eq(RightHandEpisodeEditor::getId, editor.getId());
                failUpdate.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
                failUpdate.eq(RightHandEpisodeEditor::getExportTaskId, String.valueOf(task.getId()));
                failUpdate.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_FAILED);
                failUpdate.set(
                        RightHandEpisodeEditor::getErrorMsg, StrUtil.blankToDefault(task.getErrorMessage(), "合成失败"));
                failUpdate.set(RightHandEpisodeEditor::getUpdateTime, new Date());
                int updated = rightHandEpisodeEditorMapper.update(null, failUpdate);
                if (updated == 1) {
                    composeBatchSlotCoordinator.releaseExport(editor.getId(), String.valueOf(task.getId()));
                }
                log.info("接口2 导出卡单自愈为失败终态, episodeEditorId={}, taskId={}", editor.getId(), task.getId());
            } else {
                return editor;
            }
            RightHandEpisodeEditor refreshed = rightHandEpisodeEditorMapper.selectOne(wrapper);
            return Objects.nonNull(refreshed) ? refreshed : editor;
        } catch (Exception ex) {
            log.error("接口2 导出卡单自愈异常, episodeEditorId={}", editor.getId(), ex);
            return editor;
        }
    }

    private void validateExportGroups(List<ComposeGroupDto> groups) {
        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (int i = 0; i < groups.size(); i++) {
            ComposeGroupDto group = groups.get(i);
            if (Objects.isNull(group) || CollectionUtil.isEmpty(group.getVideoUrls())) {
                log.error("接口2 第{}组视频URL为空", i);
                throw new ServiceException("参数有误");
            }
            if (Objects.isNull(group.getStoryboardId()) || group.getStoryboardId() <= 0) {
                log.error("接口2 第{}组分镜ID无效, storyboardId={}", i, group.getStoryboardId());
                throw new ServiceException("分镜ID无效");
            }
            if (!storyboardIds.add(group.getStoryboardId())) {
                log.error("接口2 分镜ID重复, storyboardId={}", group.getStoryboardId());
                throw new ServiceException("分镜ID重复");
            }
            if (group.getVideoUrls().size() > MAX_URLS_PER_GROUP) {
                log.error(
                        "接口2 第{}组视频URL数超上限, size={}, max={}",
                        i,
                        group.getVideoUrls().size(),
                        MAX_URLS_PER_GROUP);
                throw new ServiceException("素材过多");
            }
            for (String videoUrl : group.getVideoUrls()) {
                rejectForbiddenUrl(videoUrl, ComposeConstants.MATERIAL_LABEL_VIDEO, i);
            }
            if (CollectionUtil.isEmpty(group.getVideoDurations())
                    || group.getVideoDurations().size() != group.getVideoUrls().size()) {
                log.error(
                        "接口2 第{}组视频时长缺失或与URL数量不一致, urls={}, durations={}",
                        i,
                        group.getVideoUrls().size(),
                        CollectionUtil.isEmpty(group.getVideoDurations())
                                ? 0
                                : group.getVideoDurations().size());
                throw new ServiceException("视频时长有误");
            }
            for (Double duration : group.getVideoDurations()) {
                if (Objects.isNull(duration) || duration <= 0) {
                    log.error("接口2 第{}组存在非法视频时长, duration={}", i, duration);
                    throw new ServiceException("视频时长有误");
                }
            }
            validateSubtitleLength(group.getSubtitle(), i);
            rejectForbiddenUrl(group.getBgmUrl(), ComposeConstants.MATERIAL_LABEL_BGM, i);
            if (CollectionUtil.isEmpty(group.getAudioUrls())) {
                continue;
            }
            if (group.getAudioUrls().size() > MAX_URLS_PER_GROUP) {
                log.error(
                        "接口2 第{}组配音URL数超上限, size={}, max={}",
                        i,
                        group.getAudioUrls().size(),
                        MAX_URLS_PER_GROUP);
                throw new ServiceException("素材过多");
            }
            for (String audioUrl : group.getAudioUrls()) {
                rejectForbiddenUrl(audioUrl, ComposeConstants.MATERIAL_LABEL_AUDIO, i);
            }
            if (CollectionUtil.isEmpty(group.getAudioDurations())
                    || group.getAudioDurations().size() != group.getAudioUrls().size()) {
                log.error(
                        "接口2 第{}组配音时长缺失或与URL数量不一致, urls={}, durations={}",
                        i,
                        group.getAudioUrls().size(),
                        CollectionUtil.isEmpty(group.getAudioDurations())
                                ? 0
                                : group.getAudioDurations().size());
                throw new ServiceException("配音时长有误");
            }
            for (Double duration : group.getAudioDurations()) {
                if (Objects.isNull(duration) || duration <= 0) {
                    log.error("接口2 第{}组存在非法配音时长, duration={}", i, duration);
                    throw new ServiceException("配音时长有误");
                }
            }
        }
    }

    private void validateRequestTimeline(String timelineJson, List<ComposeGroupDto> groups) {
        if (StrUtil.isBlank(timelineJson)) {
            return;
        }
        TimelineData timeline = parseTimelineData(timelineJson, null);
        if (Objects.isNull(timeline)
                || !Objects.equals(timeline.getVersion(), ComposeConstants.TIMELINE_VERSION)
                || StrUtil.isBlank(timeline.getResolution())
                || !ComposeConstants.isValidResolution(timeline.getResolution())
                || Objects.isNull(timeline.getTotalDurationSeconds())
                || !Double.isFinite(timeline.getTotalDurationSeconds())
                || timeline.getTotalDurationSeconds() < 0
                || CollectionUtil.isEmpty(timeline.getSegments())
                || Objects.isNull(timeline.getBgm())) {
            log.error(
                    "接口2 时间轴结构非法, version={}, segments={}",
                    Objects.isNull(timeline) ? null : timeline.getVersion(),
                    Objects.isNull(timeline) || Objects.isNull(timeline.getSegments())
                            ? null
                            : timeline.getSegments().size());
            throw new ServiceException("时间轴格式错误");
        }

        Set<Long> segmentIds = new LinkedHashSet<>();
        for (int index = 0; index < timeline.getSegments().size(); index++) {
            TimelineSegment segment = timeline.getSegments().get(index);
            if (Objects.isNull(segment)
                    || Objects.isNull(segment.getStoryboardId())
                    || segment.getStoryboardId() <= 0
                    || Objects.isNull(segment.getVideo())
                    || Objects.isNull(segment.getVoice())
                    || Objects.isNull(segment.getSubtitle())
                    || !segmentIds.add(segment.getStoryboardId())) {
                log.error(
                        "接口2 时间轴第{}段结构非法, storyboardId={}",
                        index,
                        Objects.isNull(segment) ? null : segment.getStoryboardId());
                throw new ServiceException("时间轴格式错误");
            }
        }
        for (ComposeGroupDto group : groups) {
            if (!segmentIds.contains(group.getStoryboardId())) {
                log.error("接口2 导出分组不在工程时间轴, storyboardId={}", group.getStoryboardId());
                throw new ServiceException("分镜匹配失败");
            }
        }
    }

    private void validateSubtitleLength(String subtitle, int groupIndex) {
        if (StrUtil.isNotBlank(subtitle) && subtitle.length() > MAX_SUBTITLE_LENGTH) {
            log.error("接口2 第{}组字幕超长, length={}, max={}", groupIndex, subtitle.length(), MAX_SUBTITLE_LENGTH);
            throw new ServiceException("字幕过长");
        }
    }

    private TimelineSubtitleContext applyTimelineSubtitles(
            EpisodeExportRequest request, RightHandEpisodeEditor editor, Map<Long, RightHandGenRecord> selectedVideos) {
        List<ComposeGroupDto> groups = request.getGroups();
        String storedTimelineJson = loadTimelineJson(editor.getId());
        boolean requestTimelineProvided = StrUtil.isNotBlank(request.getTimelineJson());
        String timelineJson = requestTimelineProvided ? request.getTimelineJson() : storedTimelineJson;
        if (StrUtil.isBlank(timelineJson)) {
            log.warn("接口2 工程时间轴为空,跳过工程字幕回落, episodeEditorId={}", editor.getId());
            return new TimelineSubtitleContext(null, List.of());
        }
        TimelineData timeline = parseTimelineData(timelineJson, editor.getId());
        List<TimelineSegment> segments = Objects.isNull(timeline) ? null : timeline.getSegments();
        if (CollectionUtil.isEmpty(segments)) {
            log.warn("接口2 工程时间轴无有效分镜,跳过工程字幕回落, episodeEditorId={}", editor.getId());
            return new TimelineSubtitleContext(timeline, List.of());
        }
        if (requestTimelineProvided
                && StrUtil.isNotBlank(storedTimelineJson)
                && !Objects.equals(request.getTimelineJson(), storedTimelineJson)) {
            mergeStoredSubtitleCheckpoints(groups, timeline, storedTimelineJson, selectedVideos, editor.getId());
        }
        List<TimelineSegment> matchedSegments = TimelineSubtitleMatcher.match(groups, segments);
        for (int i = 0; i < groups.size(); i++) {
            ComposeGroupDto group = groups.get(i);
            TimelineSegment segment = matchedSegments.get(i);
            if (Objects.isNull(segment)) {
                log.warn(
                        "接口2 导出分组未匹配工程分镜,跳过工程字幕回落, episodeEditorId={}, groupIndex={}, storyboardId={}",
                        editor.getId(),
                        i,
                        group.getStoryboardId());
                continue;
            }
            TimelineSubtitleItem subtitle = segment.getSubtitle();
            if (Objects.nonNull(subtitle) && Boolean.FALSE.equals(subtitle.getShow())) {
                group.setSubtitle(null);
                group.setSubtitleCues(null);
                continue;
            }
            if (Objects.isNull(subtitle)) {
                continue;
            }
            RightHandGenRecord selectedVideo = selectedVideos.get(group.getStoryboardId());
            String selectedFingerprint = SubtitleRecognitionMediaResolver.fingerprint(group, selectedVideo);
            boolean timelineCuesMatch = StrUtil.isNotBlank(subtitle.getSourceMediaFingerprint())
                    && Objects.equals(selectedFingerprint, subtitle.getSourceMediaFingerprint());
            if (CollectionUtil.isEmpty(group.getSubtitleCues())
                    && CollectionUtil.isNotEmpty(subtitle.getCues())
                    && timelineCuesMatch) {
                group.setSubtitleCues(subtitle.getCues());
                group.setSubtitleSourceMediaFingerprint(subtitle.getSourceMediaFingerprint());
            }
            if (StrUtil.isBlank(group.getSubtitle()) && StrUtil.isNotBlank(subtitle.getText())) {
                validateSubtitleLength(subtitle.getText(), i);
                group.setSubtitle(subtitle.getText());
            }
        }
        return new TimelineSubtitleContext(timeline, matchedSegments);
    }

    private int backfillStoryboardSubtitlesWhenClientBatchEmpty(
            List<ComposeGroupDto> groups,
            List<TimelineSegment> matchedSegments,
            TimelineData timeline,
            RightHandEpisodeEditor editor,
            Long userId,
            boolean clientGroupBatchHasSubtitle) {
        if (CollectionUtil.isEmpty(groups)
                || Objects.isNull(editor)
                || Objects.isNull(userId)
                || clientGroupBatchHasSubtitle
                || hasAnyClientSubtitle(groups, timeline)) {
            return 0;
        }

        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (int index = 0; index < groups.size(); index++) {
            ComposeGroupDto group = groups.get(index);
            TimelineSegment segment = CollectionUtil.isEmpty(matchedSegments) || index >= matchedSegments.size()
                    ? null
                    : matchedSegments.get(index);
            boolean subtitleHidden = Objects.nonNull(segment)
                    && Objects.nonNull(segment.getSubtitle())
                    && Boolean.FALSE.equals(segment.getSubtitle().getShow());
            if (Objects.nonNull(group) && Objects.nonNull(group.getStoryboardId()) && !subtitleHidden) {
                storyboardIds.add(group.getStoryboardId());
            }
        }
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return 0;
        }

        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(RightHandStoryboard::getId, RightHandStoryboard::getDialogueText)
                        .in(RightHandStoryboard::getId, storyboardIds)
                        .eq(RightHandStoryboard::getProjectId, editor.getProjectId())
                        .eq(RightHandStoryboard::getEpisodeId, editor.getEpisodeId())
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, String> subtitleByStoryboardId = new HashMap<>();
        for (RightHandStoryboard storyboard : storyboards) {
            String subtitle = DialogueSubtitleFormatter.format(storyboard.getDialogueText());
            if (StrUtil.isNotBlank(subtitle)) {
                subtitleByStoryboardId.put(storyboard.getId(), subtitle);
            }
        }

        int backfilledCount = 0;
        for (int index = 0; index < groups.size(); index++) {
            ComposeGroupDto group = groups.get(index);
            if (Objects.isNull(group)) {
                continue;
            }
            String subtitle = subtitleByStoryboardId.get(group.getStoryboardId());
            if (StrUtil.isBlank(subtitle)) {
                continue;
            }
            validateSubtitleLength(subtitle, index);
            group.setSubtitle(subtitle);
            TimelineSegment segment = CollectionUtil.isEmpty(matchedSegments) || index >= matchedSegments.size()
                    ? null
                    : matchedSegments.get(index);
            TimelineSubtitleItem timelineSubtitle = Objects.isNull(segment) ? null : segment.getSubtitle();
            if (Objects.nonNull(timelineSubtitle) && !Boolean.FALSE.equals(timelineSubtitle.getShow())) {
                timelineSubtitle.setText(subtitle);
            }
            backfilledCount++;
        }
        if (backfilledCount > 0) {
            log.info("接口2 服务端分镜字幕整批兜底完成, episodeEditorId={}, count={}", editor.getId(), backfilledCount);
        }
        return backfilledCount;
    }

    private boolean hasAnyClientSubtitle(List<ComposeGroupDto> groups, TimelineData timeline) {
        if (hasAnyGroupSubtitle(groups)) {
            return true;
        }
        if (Objects.isNull(timeline) || CollectionUtil.isEmpty(timeline.getSegments())) {
            return false;
        }
        for (TimelineSegment segment : timeline.getSegments()) {
            TimelineSubtitleItem subtitle = Objects.isNull(segment) ? null : segment.getSubtitle();
            if (Objects.nonNull(subtitle)
                    && (StrUtil.isNotBlank(DialogueSubtitleFormatter.format(subtitle.getText()))
                            || hasValidSubtitleCues(subtitle.getCues()))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasAnyGroupSubtitle(List<ComposeGroupDto> groups) {
        if (CollectionUtil.isEmpty(groups)) {
            return false;
        }
        for (ComposeGroupDto group : groups) {
            if (Objects.nonNull(group)
                    && (StrUtil.isNotBlank(DialogueSubtitleFormatter.format(group.getSubtitle()))
                            || hasValidSubtitleCues(group.getSubtitleCues()))) {
                return true;
            }
        }
        return false;
    }

    private boolean hasValidSubtitleCues(List<TimedSubtitleCue> cues) {
        if (CollectionUtil.isEmpty(cues)) {
            return false;
        }
        for (TimedSubtitleCue cue : cues) {
            if (Objects.nonNull(cue)
                    && Objects.nonNull(cue.getStartSeconds())
                    && Objects.nonNull(cue.getEndSeconds())
                    && cue.getEndSeconds() > cue.getStartSeconds()
                    && StrUtil.isNotBlank(cue.getText())) {
                return true;
            }
        }
        return false;
    }

    private int rematchExistingAsrCueSpeakers(List<ComposeGroupDto> groups, List<TimelineSegment> matchedSegments) {
        if (CollectionUtil.isEmpty(groups)) {
            return 0;
        }
        int rematchedCount = 0;
        for (int index = 0; index < groups.size(); index++) {
            ComposeGroupDto group = groups.get(index);
            if (Objects.isNull(group) || CollectionUtil.isEmpty(group.getSubtitleCues())) {
                continue;
            }
            List<TimedSubtitleCue> nonNullCues =
                    group.getSubtitleCues().stream().filter(Objects::nonNull).toList();
            boolean onlyAsrCues = CollectionUtil.isNotEmpty(nonNullCues)
                    && nonNullCues.stream()
                            .allMatch(cue -> "ASR".equalsIgnoreCase(StrUtil.blankToDefault(cue.getSource(), "")));
            String formattedDialogue = DialogueSubtitleFormatter.format(group.getSubtitle());
            if (!onlyAsrCues || StrUtil.isBlank(formattedDialogue)) {
                continue;
            }
            double mediaDuration = SubtitleRecognitionMediaResolver.resolveDurations(group).stream()
                    .filter(Objects::nonNull)
                    .mapToDouble(Double::doubleValue)
                    .sum();
            List<TimedSubtitleCue> rematched =
                    SubtitleSpeakerMatcher.match(nonNullCues, formattedDialogue, mediaDuration);
            if (CollectionUtil.isEmpty(rematched)) {
                continue;
            }
            group.setSubtitle(formattedDialogue);
            group.setSubtitleCues(rematched);
            TimelineSegment segment = CollectionUtil.isEmpty(matchedSegments) || index >= matchedSegments.size()
                    ? null
                    : matchedSegments.get(index);
            TimelineSubtitleItem timelineSubtitle = Objects.isNull(segment) ? null : segment.getSubtitle();
            if (Objects.nonNull(timelineSubtitle) && !Boolean.FALSE.equals(timelineSubtitle.getShow())) {
                timelineSubtitle.setText(formattedDialogue);
                timelineSubtitle.setCues(rematched);
                if (StrUtil.isNotBlank(group.getSubtitleSourceMediaFingerprint())) {
                    timelineSubtitle.setSourceMediaFingerprint(group.getSubtitleSourceMediaFingerprint());
                }
                timelineSubtitle.setSourceDialogueFingerprint(SubtitleDialogueFingerprint.of(formattedDialogue));
            }
            rematchedCount++;
        }
        return rematchedCount;
    }

    private void mergeStoredSubtitleCheckpoints(
            List<ComposeGroupDto> groups,
            TimelineData requestTimeline,
            String storedTimelineJson,
            Map<Long, RightHandGenRecord> selectedVideos,
            Long episodeEditorId) {
        TimelineData storedTimeline = parseTimelineData(storedTimelineJson, episodeEditorId);
        if (Objects.isNull(storedTimeline) || CollectionUtil.isEmpty(storedTimeline.getSegments())) {
            return;
        }
        List<TimelineSegment> requestSegments = TimelineSubtitleMatcher.match(groups, requestTimeline.getSegments());
        List<TimelineSegment> storedSegments = TimelineSubtitleMatcher.match(groups, storedTimeline.getSegments());
        for (int index = 0; index < groups.size(); index++) {
            TimelineSegment requestSegment = requestSegments.get(index);
            TimelineSegment storedSegment = storedSegments.get(index);
            if (Objects.isNull(requestSegment)
                    || Objects.isNull(storedSegment)
                    || Objects.isNull(storedSegment.getSubtitle())) {
                continue;
            }
            TimelineSubtitleItem requestSubtitle = requestSegment.getSubtitle();
            TimelineSubtitleItem storedSubtitle = storedSegment.getSubtitle();
            String effectiveDialogue = StrUtil.isNotBlank(groups.get(index).getSubtitle())
                    ? groups.get(index).getSubtitle()
                    : Objects.isNull(requestSubtitle) ? null : requestSubtitle.getText();
            if (StrUtil.isBlank(DialogueSubtitleFormatter.format(effectiveDialogue))) {
                continue;
            }
            RightHandGenRecord selectedVideo =
                    selectedVideos.get(groups.get(index).getStoryboardId());
            String currentFingerprint = SubtitleRecognitionMediaResolver.fingerprint(groups.get(index), selectedVideo);
            if (!isReusableCheckpoint(storedSubtitle, currentFingerprint)
                    || isReusableCheckpoint(requestSubtitle, currentFingerprint)) {
                continue;
            }
            if (Objects.isNull(requestSubtitle)) {
                requestSubtitle = new TimelineSubtitleItem();
                requestSegment.setSubtitle(requestSubtitle);
                requestSubtitle.setText(DialogueSubtitleFormatter.format(effectiveDialogue));
                requestSubtitle.setFontSize(storedSubtitle.getFontSize());
                requestSubtitle.setFontColor(storedSubtitle.getFontColor());
                requestSubtitle.setFontFamily(storedSubtitle.getFontFamily());
                requestSubtitle.setPosition(storedSubtitle.getPosition());
                requestSubtitle.setShow(true);
            }
            requestSubtitle.setCues(storedSubtitle.getCues());
            requestSubtitle.setSourceMediaFingerprint(storedSubtitle.getSourceMediaFingerprint());
            requestSubtitle.setSourceDialogueFingerprint(storedSubtitle.getSourceDialogueFingerprint());
            requestSubtitle.setRecognitionStatus(storedSubtitle.getRecognitionStatus());
            requestSubtitle.setRecognitionProvider(storedSubtitle.getRecognitionProvider());
            requestSubtitle.setRecognitionUpdatedAt(storedSubtitle.getRecognitionUpdatedAt());
            requestSubtitle.setRecognitionError(null);
        }
    }

    private boolean isReusableCheckpoint(TimelineSubtitleItem subtitle, String currentFingerprint) {
        if (Objects.isNull(subtitle)
                || Objects.equals(subtitle.getRecognitionStatus(), SubtitleRecognitionStatus.PROCESSING)
                || Objects.equals(subtitle.getRecognitionStatus(), SubtitleRecognitionStatus.FAILED)) {
            return false;
        }
        boolean stableTextFallback =
                Objects.equals(subtitle.getRecognitionStatus(), SubtitleRecognitionStatus.TEXT_FALLBACK)
                        && StrUtil.isNotBlank(subtitle.getSourceDialogueFingerprint())
                        && StrUtil.isNotBlank(subtitle.getRecognitionProvider());
        return (CollectionUtil.isNotEmpty(subtitle.getCues()) || stableTextFallback)
                && StrUtil.isNotBlank(currentFingerprint)
                && Objects.equals(currentFingerprint, subtitle.getSourceMediaFingerprint());
    }

    private Map<Long, RightHandGenRecord> synchronizeExportGroupVideos(
            List<ComposeGroupDto> groups, RightHandEpisodeEditor editor, Long userId) {
        Set<Long> storyboardIds = new LinkedHashSet<>();
        for (ComposeGroupDto group : groups) {
            if (Objects.nonNull(group)
                    && Objects.nonNull(group.getStoryboardId())
                    && group.getVideoUrls().size() == 1) {
                storyboardIds.add(group.getStoryboardId());
            }
        }
        Map<Long, RightHandGenRecord> selectedVideos = storyboardVideoSelectionResolver.resolve(
                editor.getProjectId(), editor.getEpisodeId(), userId, storyboardIds);
        for (ComposeGroupDto group : groups) {
            if (Objects.isNull(group)
                    || Objects.isNull(group.getStoryboardId())
                    || group.getVideoUrls().size() != 1) {
                continue;
            }
            RightHandGenRecord selected = selectedVideos.get(group.getStoryboardId());
            if (Objects.isNull(selected)) {
                continue;
            }
            if (Objects.isNull(selected.getVideoDuration()) || selected.getVideoDuration() <= 0) {
                log.error("接口2 当前分镜视频时长无效, storyboardId={}, recordId={}", group.getStoryboardId(), selected.getId());
                throw new ServiceException("视频时长有误");
            }
            String selectedUrl = mediaUrlResolver.toFullUrl(selected.getFileUrl());
            boolean videoChanged = !Objects.equals(
                    normalizeFingerprintUrl(group.getVideoUrls().get(0)), normalizeFingerprintUrl(selectedUrl));
            group.setVideoUrls(List.of(selectedUrl));
            group.setVideoDurations(List.of(selected.getVideoDuration().doubleValue()));

            String selectedFingerprint = SubtitleRecognitionMediaResolver.fingerprint(group, selected);
            boolean cueFingerprintMismatch = CollectionUtil.isNotEmpty(group.getSubtitleCues())
                    && !Objects.equals(selectedFingerprint, group.getSubtitleSourceMediaFingerprint());
            if (cueFingerprintMismatch) {
                group.setSubtitleCues(null);
                group.setSubtitleSourceMediaFingerprint(null);
            }
            if (videoChanged) {
                log.info(
                        "接口2 分镜视频已刷新, episodeEditorId={}, storyboardId={}, recordId={}",
                        editor.getId(),
                        group.getStoryboardId(),
                        selected.getId());
            }
        }
        return selectedVideos;
    }

    private TimelineData parseTimelineData(String timelineJson, Long episodeEditorId) {
        try {
            return JSON.parseObject(timelineJson, TimelineData.class);
        } catch (Exception ex) {
            log.warn("接口2 工程时间轴解析失败,跳过工程字幕回落, episodeEditorId={}, err={}", episodeEditorId, ex.getMessage());
            return null;
        }
    }

    private record TimelineSubtitleContext(TimelineData timeline, List<TimelineSegment> matchedSegments) {}

    private String loadTimelineJson(Long episodeEditorId) {
        RightHandEpisodeEditor record =
                rightHandEpisodeEditorMapper.selectOne(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                        .select(RightHandEpisodeEditor::getId, RightHandEpisodeEditor::getTimelineJson)
                        .eq(RightHandEpisodeEditor::getId, episodeEditorId)
                        .last("LIMIT 1"));
        return Objects.isNull(record) ? null : record.getTimelineJson();
    }

    private void normalizeComposeGroupAudio(List<ComposeGroupDto> groups, Long userId, Long projectId, Long episodeId) {
        if (Objects.isNull(projectId) || Objects.isNull(episodeId) || !hasAnyGroupAudio(groups)) {
            return;
        }
        List<RightHandGenRecord> composeRecords =
                rightHandGenRecordMapper.selectList(Wrappers.<RightHandGenRecord>lambdaQuery()
                        .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                        .eq(RightHandGenRecord::getProjectId, projectId)
                        .eq(RightHandGenRecord::getEpisodeId, episodeId)
                        .eq(RightHandGenRecord::getUserId, userId)
                        .eq(RightHandGenRecord::getGenType, GenTypeEnum.COMPOSE.getValue())
                        .isNotNull(RightHandGenRecord::getFileUrl));
        if (CollectionUtil.isEmpty(composeRecords)) {
            return;
        }
        Set<String> composePaths = new LinkedHashSet<>();
        for (RightHandGenRecord record : composeRecords) {
            String normalized = normalizeFingerprintUrl(record.getFileUrl());
            if (StrUtil.isNotBlank(normalized)) {
                composePaths.add(normalized);
            }
        }
        if (CollectionUtil.isEmpty(composePaths)) {
            return;
        }
        for (int i = 0; i < groups.size(); i++) {
            ComposeGroupDto group = groups.get(i);
            if (Objects.isNull(group)
                    || CollectionUtil.isEmpty(group.getAudioUrls())
                    || CollectionUtil.isEmpty(group.getVideoUrls())) {
                continue;
            }
            for (String videoUrl : group.getVideoUrls()) {
                String candidate = normalizeFingerprintUrl(videoUrl);
                if (StrUtil.isNotBlank(candidate) && composePaths.contains(candidate)) {
                    log.warn(
                            "接口2 配音视频段冗余配音已自动忽略, userId={}, projectId={}, episodeId={}, "
                                    + "groupIndex={}, videoUrl={}",
                            userId,
                            projectId,
                            episodeId,
                            i,
                            videoUrl);
                    group.setAudioUrls(null);
                    group.setAudioDurations(null);
                    break;
                }
            }
        }
    }

    private boolean hasAnyGroupAudio(List<ComposeGroupDto> groups) {
        for (ComposeGroupDto group : groups) {
            if (Objects.nonNull(group) && CollectionUtil.isNotEmpty(group.getAudioUrls())) {
                return true;
            }
        }
        return false;
    }

    private RightHandEpisodeEditor resolveEditor(EpisodeExportRequest request, Long userId) {
        if (Objects.nonNull(request.getEpisodeEditorId())) {
            RightHandEpisodeEditor editor = rightHandEpisodeEditorMapper.selectById(request.getEpisodeEditorId());
            if (Objects.isNull(editor) || !Objects.equals(DEL_FLAG_NORMAL, editor.getDelFlag())) {
                log.error("接口2 剧集剪辑记录缺失, episodeEditorId={}", request.getEpisodeEditorId());
                throw new ServiceException("记录不存在");
            }
            if (!Objects.equals(editor.getUserId(), userId)) {
                log.error(
                        "接口2 剪辑记录越权, episodeEditorId={}, ownerId={}, userId={}",
                        editor.getId(),
                        editor.getUserId(),
                        userId);
                throw new ServiceException("无权操作");
            }
            return editor;
        }
        if (Objects.isNull(request.getProjectId()) || Objects.isNull(request.getEpisodeId())) {
            log.error(
                    "接口2 未传 episodeEditorId 且 projectId/episodeId 不全, projectId={}, episodeId={}",
                    request.getProjectId(),
                    request.getEpisodeId());
            throw new ServiceException("参数有误");
        }
        RightHandComicProject project = rightHandComicProjectService.getById(request.getProjectId());
        if (Objects.isNull(project) || !Objects.equals(project.getUserId(), userId)) {
            log.error("接口2 项目缺失或越权, projectId={}, userId={}", request.getProjectId(), userId);
            throw new ServiceException("项目不存在");
        }
        RightHandEpisodeEditor existed = selectLatestEditor(request.getProjectId(), request.getEpisodeId(), userId);
        if (Objects.nonNull(existed)) {
            return existed;
        }
        RightHandEpisodeEditor created = new RightHandEpisodeEditor();
        created.setUserId(userId);
        created.setProjectId(request.getProjectId());
        created.setEpisodeId(request.getEpisodeId());
        created.setExportStatus(0);
        created.setExportProgress(0);
        created.setDelFlag(DEL_FLAG_NORMAL);
        Date now = new Date();
        created.setCreateTime(now);
        created.setUpdateTime(now);
        created.setCreateBy(String.valueOf(userId));
        try {
            rightHandEpisodeEditorMapper.insert(created);
        } catch (DuplicateKeyException e) {
            RightHandEpisodeEditor concurrent =
                    selectLatestEditor(request.getProjectId(), request.getEpisodeId(), userId);
            if (Objects.nonNull(concurrent)) {
                log.info(
                        "接口2 并发建档冲突复用已有记录, episodeEditorId={}, projectId={}, episodeId={}, userId={}",
                        concurrent.getId(),
                        request.getProjectId(),
                        request.getEpisodeId(),
                        userId);
                return concurrent;
            }
            log.error(
                    "接口2 建档唯一键冲突且复查无记录, projectId={}, episodeId={}, userId={}",
                    request.getProjectId(),
                    request.getEpisodeId(),
                    userId,
                    e);
            throw new ServiceException("剪辑记录创建失败，请重试");
        }
        log.info(
                "接口2 自动创建剪辑记录, episodeEditorId={}, projectId={}, episodeId={}, userId={}",
                created.getId(),
                request.getProjectId(),
                request.getEpisodeId(),
                userId);
        return created;
    }

    private RightHandEpisodeEditor selectLatestEditor(Long projectId, Long episodeId, Long userId) {
        return rightHandEpisodeEditorMapper.selectOne(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                .select(
                        RightHandEpisodeEditor::getId,
                        RightHandEpisodeEditor::getUserId,
                        RightHandEpisodeEditor::getProjectId,
                        RightHandEpisodeEditor::getEpisodeId,
                        RightHandEpisodeEditor::getExportStatus,
                        RightHandEpisodeEditor::getExportTaskId,
                        RightHandEpisodeEditor::getFinalVideoUrl,
                        RightHandEpisodeEditor::getPendingVideoUrl,
                        RightHandEpisodeEditor::getExportFingerprint,
                        RightHandEpisodeEditor::getUpdateTime,
                        RightHandEpisodeEditor::getDelFlag)
                .eq(RightHandEpisodeEditor::getUserId, userId)
                .eq(RightHandEpisodeEditor::getProjectId, projectId)
                .eq(RightHandEpisodeEditor::getEpisodeId, episodeId)
                .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                .orderByDesc(RightHandEpisodeEditor::getId)
                .last("LIMIT 1"));
    }

    private static final long EXPORT_ACCEPTING_GRACE_MS = 10L * 60L * 1000L;

    private EpisodeExportResult resolveInFlightExport(RightHandEpisodeEditor editor) {
        if (!Objects.equals(editor.getExportStatus(), ComposeConstants.EXPORT_STATUS_COMPOSING)) {
            return null;
        }
        String taskIdStr = editor.getExportTaskId();
        if (StrUtil.isBlank(taskIdStr) || !NumberUtil.isLong(taskIdStr)) {
            Date updateTime = editor.getUpdateTime();
            if (Objects.nonNull(updateTime)
                    && System.currentTimeMillis() - updateTime.getTime() < EXPORT_ACCEPTING_GRACE_MS) {
                log.info("接口2 命中字幕同步受理任务,幂等返回, episodeEditorId={}, updateTime={}", editor.getId(), updateTime);
                return buildInFlightExportResult(editor, null);
            }
            return null;
        }
        RightHandMediaTask task = rightHandMediaTaskMapper.selectOne(Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(RightHandMediaTask::getId, RightHandMediaTask::getStatus)
                .eq(RightHandMediaTask::getId, Long.parseLong(taskIdStr))
                .eq(RightHandMediaTask::getUserId, editor.getUserId())
                .eq(RightHandMediaTask::getProjectId, editor.getProjectId())
                .eq(RightHandMediaTask::getEpisodeId, editor.getEpisodeId())
                .eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE)
                .eq(RightHandMediaTask::getCallbackCategory, ComposeConstants.CALLBACK_EPISODE_EDITOR)
                .eq(RightHandMediaTask::getCallbackRecordId, editor.getId())
                .last("LIMIT 1"));
        if (Objects.isNull(task)) {
            return null;
        }
        log.info(
                "接口2 命中已有导出任务,幂等返回, episodeEditorId={}, taskId={}, status={}",
                editor.getId(),
                task.getId(),
                task.getStatus());
        return buildInFlightExportResult(editor, String.valueOf(task.getId()));
    }

    private EpisodeExportResult buildInFlightExportResult(RightHandEpisodeEditor editor, String exportTaskId) {
        EpisodeExportResult result = new EpisodeExportResult();
        result.setEpisodeEditorId(editor.getId());
        result.setExportTaskId(exportTaskId);
        result.setExportStatus(ComposeConstants.EXPORT_STATUS_COMPOSING);
        result.setReused(Boolean.FALSE);
        return result;
    }

    private AiModelConfigVo resolveVoiceModel(Long voiceModelId) {
        if (Objects.isNull(voiceModelId)) {
            log.error("接口1 配音模型ID为空");
            throw new ServiceException("参数有误");
        }
        AiModelConfigVo modelConfig = aiModelConfigService.selectByModelId(voiceModelId, "audio");
        if (Objects.isNull(modelConfig) || StrUtil.isBlank(modelConfig.getModelCode())) {
            log.error("接口1 配音模型不存在, voiceModelId={}", voiceModelId);
            throw new ServiceException("模型异常");
        }
        if (!"audio".equalsIgnoreCase(modelConfig.getModelType())) {
            log.error("接口1 配音模型类型错误, voiceModelId={}, modelType={}", voiceModelId, modelConfig.getModelType());
            throw new ServiceException("模型类型错误");
        }
        return modelConfig;
    }

    private void validateVoiceoverText(String ttsText, ResolvedSegmentVoice voice) {
        int textLength = StrUtil.length(ttsText);
        if (textLength > MAX_VOICEOVER_TEXT_LENGTH) {
            log.info(
                    "接口1 配音文本过长, modelCode={}, textLen={}, max={}",
                    voice.modelConfig.getModelCode(),
                    textLength,
                    MAX_VOICEOVER_TEXT_LENGTH);
            throw TaskErrorPresentation.fromCode(TaskErrorCode.USER_INPUT_TOO_LONG, "文本过长，请精简");
        }
    }

    @Override
    public ComposeStatusResult queryComposeStatus(ComposeStatusRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getComposeBatchId())) {
            log.error("合成进度查询入参非法: composeBatchId 为空");
            throw new ServiceException("参数有误");
        }
        String batchId = request.getComposeBatchId().trim();
        Long userId = SecurityUtils.getUserId();

        List<RightHandAudioRecord> audioRecords = listComposeBatchAudioRecords(batchId, userId);
        if (CollectionUtil.isEmpty(audioRecords)) {
            log.info("合成进度查询: 批次不存在或不属于当前用户, batchId={}, userId={}", batchId, userId);
            throw new ServiceException("批次不存在");
        }
        if (selfHealStuckVoiceover(audioRecords, userId)) {
            audioRecords = listComposeBatchAudioRecords(batchId, userId);
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
        }

        int total = audioRecords.size();
        int succeeded = 0;
        int failed = 0;
        boolean cancelled = false;
        String firstAudioError = null;
        for (RightHandAudioRecord ar : audioRecords) {
            if (MediaTaskStatus.SUCCEEDED.name().equals(ar.getStatus())) {
                succeeded++;
            } else if (MediaTaskStatus.FAILED.name().equals(ar.getStatus())) {
                failed++;
                cancelled = cancelled || "用户取消".equals(ar.getErrorMessage());
                if (StrUtil.isBlank(firstAudioError) && StrUtil.isNotBlank(ar.getErrorMessage())) {
                    firstAudioError = ar.getErrorMessage();
                }
            }
        }

        ComposeStatusResult result = new ComposeStatusResult();
        result.setComposeBatchId(batchId);
        result.setAudioTotal(total);
        result.setAudioSucceeded(succeeded);
        result.setAudioFailed(failed);

        RightHandMediaTask composeTask = rightHandMediaTaskMapper.selectOne(Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(
                        RightHandMediaTask::getId, RightHandMediaTask::getStatus,
                        RightHandMediaTask::getOssUrl, RightHandMediaTask::getOutputDurationSeconds)
                .eq(RightHandMediaTask::getComposeBatchId, batchId)
                .eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE)
                .eq(RightHandMediaTask::getUserId, userId)
                .orderByDesc(RightHandMediaTask::getId)
                .last("LIMIT 1"));

        if (cancelled) {
            result.setStatus(COMPOSE_STATUS_FAILED);
            result.setErrorMessage("用户取消");
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
        } else if (composeBatchStore.isFailed(batchId)) {
            result.setStatus(COMPOSE_STATUS_FAILED);
            result.setErrorMessage(StrUtil.isNotBlank(firstAudioError) ? firstAudioError : "合成失败");
        } else if (Objects.nonNull(composeTask)) {
            if (MediaTaskStatus.SUCCEEDED.name().equals(composeTask.getStatus())
                    && StrUtil.isNotBlank(composeTask.getOssUrl())) {
                result.setStatus(COMPOSE_STATUS_SUCCEEDED);
                result.setVideoUrl(composeTask.getOssUrl());
                result.setVideoDuration(composeTask.getOutputDurationSeconds());
            } else if (MediaTaskStatus.FAILED.name().equals(composeTask.getStatus())) {
                result.setStatus(COMPOSE_STATUS_FAILED);
                result.setErrorMessage("合成失败");
            } else {
                result.setStatus(COMPOSE_STATUS_COMPOSING);
            }
        } else if (failed > 0 || composeBatchStore.isFailed(batchId)) {
            result.setStatus(COMPOSE_STATUS_FAILED);
            result.setErrorMessage(StrUtil.isNotBlank(firstAudioError) ? firstAudioError : "合成失败");
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
        } else if (succeeded == total) {
            selfHealComposeNotTriggered(batchId, audioRecords, userId);
            if (composeBatchStore.isFailed(batchId)) {
                result.setStatus(COMPOSE_STATUS_FAILED);
                result.setErrorMessage("合成失败");
            } else {
                result.setStatus(COMPOSE_STATUS_COMPOSING);
            }
        } else {
            result.setStatus(COMPOSE_STATUS_VOICING);
        }
        return result;
    }

    private void requireExportSubmissionActive(Long episodeEditorId, String runToken) {
        LambdaUpdateWrapper<RightHandEpisodeEditor> checkpoint = Wrappers.lambdaUpdate();
        checkpoint.eq(RightHandEpisodeEditor::getId, episodeEditorId);
        checkpoint.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
        checkpoint.eq(RightHandEpisodeEditor::getExportTaskId, runToken);
        checkpoint.set(RightHandEpisodeEditor::getUpdateTime, new Date());
        if (rightHandEpisodeEditorMapper.update(null, checkpoint) != 1) {
            log.info("接口2 导出提交检查点失效, episodeEditorId={}, runToken={}", episodeEditorId, runToken);
            throw new ServiceException("任务已停止");
        }
    }

    private String voiceoverSubmissionScope(String batchId) {
        return "voiceover:" + batchId;
    }

    private String exportSubmissionScope(Long episodeEditorId) {
        return "export:" + episodeEditorId;
    }

    @Override
    public void cancelVoiceover(ComposeStatusRequest request) {
        if (Objects.isNull(request) || StrUtil.isBlank(request.getComposeBatchId())) {
            throw new ServiceException("参数有误");
        }
        String batchId = request.getComposeBatchId().trim();
        Long userId = SecurityUtils.getUserId();
        List<RightHandAudioRecord> records =
                rightHandAudioRecordMapper.selectList(Wrappers.<RightHandAudioRecord>lambdaQuery()
                        .select(RightHandAudioRecord::getId, RightHandAudioRecord::getStatus)
                        .eq(RightHandAudioRecord::getComposeBatchId, batchId)
                        .eq(RightHandAudioRecord::getUserId, userId)
                        .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(records)) {
            throw new ServiceException("批次不存在");
        }
        batchParentSubmissionGuard.execute(voiceoverSubmissionScope(batchId), () -> {
            List<RightHandAudioRecord> lockedRecords =
                    rightHandAudioRecordMapper.selectList(Wrappers.<RightHandAudioRecord>lambdaQuery()
                            .select(
                                    RightHandAudioRecord::getId,
                                    RightHandAudioRecord::getStatus,
                                    RightHandAudioRecord::getErrorMessage)
                            .eq(RightHandAudioRecord::getComposeBatchId, batchId)
                            .eq(RightHandAudioRecord::getUserId, userId)
                            .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
            if (CollectionUtil.isEmpty(lockedRecords)) {
                throw new ServiceException("批次不存在");
            }
            RightHandMediaTask composeTask =
                    rightHandMediaTaskMapper.selectOne(Wrappers.<RightHandMediaTask>lambdaQuery()
                            .select(
                                    RightHandMediaTask::getId,
                                    RightHandMediaTask::getStatus,
                                    RightHandMediaTask::getOssUrl)
                            .eq(RightHandMediaTask::getComposeBatchId, batchId)
                            .eq(RightHandMediaTask::getUserId, userId)
                            .eq(RightHandMediaTask::getMediaType, ComposeConstants.MEDIA_TYPE_COMPOSE)
                            .orderByDesc(RightHandMediaTask::getId)
                            .last("LIMIT 1"));
            boolean persistedFailed = lockedRecords.stream()
                    .anyMatch(record -> MediaTaskStatus.FAILED.name().equals(record.getStatus()));
            if (persistedFailed
                    || (Objects.nonNull(composeTask)
                            && (MediaTaskStatus.FAILED.name().equals(composeTask.getStatus())
                                    || (MediaTaskStatus.SUCCEEDED.name().equals(composeTask.getStatus())
                                            && StrUtil.isNotBlank(composeTask.getOssUrl()))))) {
                throw new ServiceException("任务已停止");
            }

            LambdaUpdateWrapper<RightHandAudioRecord> cancelUpdate = Wrappers.lambdaUpdate();
            cancelUpdate.eq(RightHandAudioRecord::getComposeBatchId, batchId);
            cancelUpdate.eq(RightHandAudioRecord::getUserId, userId);
            cancelUpdate.eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL);
            cancelUpdate.and(wrapper -> wrapper.isNull(RightHandAudioRecord::getStatus)
                    .or()
                    .ne(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name()));
            cancelUpdate.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
            cancelUpdate.set(RightHandAudioRecord::getErrorMessage, "用户取消");
            cancelUpdate.set(RightHandAudioRecord::getUpdateTime, new Date());
            cancelUpdate.set(RightHandAudioRecord::getUpdateBy, String.valueOf(userId));
            rightHandAudioRecordMapper.update(null, cancelUpdate);
            List<RightHandAudioRecord> cancelledRecords =
                    rightHandAudioRecordMapper.selectList(Wrappers.<RightHandAudioRecord>lambdaQuery()
                            .select(RightHandAudioRecord::getId)
                            .eq(RightHandAudioRecord::getComposeBatchId, batchId)
                            .eq(RightHandAudioRecord::getUserId, userId)
                            .eq(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name())
                            .eq(RightHandAudioRecord::getErrorMessage, "用户取消")
                            .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL)
                            .last("LIMIT 1"));
            if (CollectionUtil.isEmpty(cancelledRecords)) {
                log.error("接口1 一键配音取消持久化失败, batchId={}, userId={}", batchId, userId);
                throw new ServiceException("任务繁忙，请稍后");
            }
            try {
                composeBatchStore.markFailed(batchId);
                composeBatchStore.clearContext(batchId);
            } catch (Exception markerEx) {
                log.warn("接口1 一键配音取消缓存清理异常, batchId={}, err={}", batchId, markerEx.getMessage());
            }
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
            log.info("接口1 一键配音已取消, batchId={}, userId={}", batchId, userId);
            return Boolean.TRUE;
        });
    }

    @Override
    public void cancelExport(EpisodeExportStatusRequest request) {
        if (Objects.isNull(request)
                || (Objects.isNull(request.getEpisodeEditorId())
                        && (Objects.isNull(request.getProjectId()) || Objects.isNull(request.getEpisodeId())))) {
            throw new ServiceException("参数有误");
        }
        Long userId = SecurityUtils.getUserId();
        LambdaQueryWrapper<RightHandEpisodeEditor> query = Wrappers.lambdaQuery();
        query.select(
                RightHandEpisodeEditor::getId,
                RightHandEpisodeEditor::getExportStatus,
                RightHandEpisodeEditor::getExportTaskId);
        query.eq(RightHandEpisodeEditor::getUserId, userId);
        query.eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL);
        if (Objects.nonNull(request.getEpisodeEditorId())) {
            query.eq(RightHandEpisodeEditor::getId, request.getEpisodeEditorId());
        } else {
            query.eq(RightHandEpisodeEditor::getProjectId, request.getProjectId());
            query.eq(RightHandEpisodeEditor::getEpisodeId, request.getEpisodeId());
        }
        query.orderByDesc(RightHandEpisodeEditor::getId).last("LIMIT 1");
        RightHandEpisodeEditor editor = rightHandEpisodeEditorMapper.selectOne(query);
        if (Objects.isNull(editor)) {
            throw new ServiceException("记录不存在");
        }
        batchParentSubmissionGuard.execute(exportSubmissionScope(editor.getId()), () -> {
            RightHandEpisodeEditor lockedEditor =
                    rightHandEpisodeEditorMapper.selectOne(Wrappers.<RightHandEpisodeEditor>lambdaQuery()
                            .select(
                                    RightHandEpisodeEditor::getId,
                                    RightHandEpisodeEditor::getExportStatus,
                                    RightHandEpisodeEditor::getExportTaskId)
                            .eq(RightHandEpisodeEditor::getId, editor.getId())
                            .eq(RightHandEpisodeEditor::getUserId, userId)
                            .eq(RightHandEpisodeEditor::getDelFlag, DEL_FLAG_NORMAL)
                            .last("LIMIT 1"));
            if (Objects.isNull(lockedEditor)) {
                throw new ServiceException("记录不存在");
            }
            LambdaUpdateWrapper<RightHandEpisodeEditor> cancel = Wrappers.lambdaUpdate();
            cancel.eq(RightHandEpisodeEditor::getId, lockedEditor.getId());
            cancel.eq(RightHandEpisodeEditor::getUserId, userId);
            cancel.eq(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_COMPOSING);
            cancel.set(RightHandEpisodeEditor::getExportStatus, ComposeConstants.EXPORT_STATUS_FAILED);
            cancel.set(RightHandEpisodeEditor::getErrorMsg, "用户取消");
            cancel.set(RightHandEpisodeEditor::getUpdateTime, new Date());
            cancel.set(RightHandEpisodeEditor::getUpdateBy, String.valueOf(userId));
            if (rightHandEpisodeEditorMapper.update(null, cancel) != 1) {
                throw new ServiceException("任务已停止");
            }
            composeBatchSlotCoordinator.releaseExport(lockedEditor.getId(), lockedEditor.getExportTaskId());
            log.info("接口2 导出已取消, episodeEditorId={}, taskId={}", lockedEditor.getId(), lockedEditor.getExportTaskId());
            return Boolean.TRUE;
        });
    }

    private List<RightHandAudioRecord> listComposeBatchAudioRecords(String batchId, Long userId) {
        return rightHandAudioRecordMapper.selectList(Wrappers.<RightHandAudioRecord>lambdaQuery()
                .select(
                        RightHandAudioRecord::getId,
                        RightHandAudioRecord::getStatus,
                        RightHandAudioRecord::getErrorMessage,
                        RightHandAudioRecord::getTtsMediaTaskId,
                        RightHandAudioRecord::getCreateTime,
                        RightHandAudioRecord::getUpdateTime)
                .eq(RightHandAudioRecord::getComposeBatchId, batchId)
                .eq(RightHandAudioRecord::getUserId, userId)
                .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
    }

    private boolean selfHealStuckVoiceover(List<RightHandAudioRecord> audioRecords, Long userId) {
        List<RightHandAudioRecord> processing = new ArrayList<>();
        for (RightHandAudioRecord record : audioRecords) {
            if (MediaTaskStatus.PROCESSING.name().equals(record.getStatus())) {
                processing.add(record);
            }
        }
        if (CollectionUtil.isEmpty(processing)) {
            return false;
        }
        boolean healed = false;
        try {
            Map<Long, RightHandMediaTask> taskByAudioRecordId = loadAudioMediaTasks(audioRecords);
            long lastDispatchActivity = 0L;
            for (RightHandMediaTask task : taskByAudioRecordId.values()) {
                Date activity = Objects.nonNull(task.getUpdateTime()) ? task.getUpdateTime() : task.getCreateTime();
                if (Objects.nonNull(activity)) {
                    lastDispatchActivity = Math.max(lastDispatchActivity, activity.getTime());
                }
            }
            long now = System.currentTimeMillis();
            for (RightHandAudioRecord record : processing) {
                RightHandMediaTask mediaTask = taskByAudioRecordId.get(record.getId());
                if (Objects.nonNull(mediaTask)) {
                    if (MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())
                            && StrUtil.isNotBlank(mediaTask.getOssUrl())) {
                        applicationEventPublisher.publishEvent(
                                new MediaTaskOssPersistedEvent(this, mediaTask.getId(), mediaTask.getUserId()));
                        healed = true;
                        log.info(
                                "接口1 配音卡单自愈(任务已成功重发事件), audioRecordId={}, mediaTaskId={}",
                                record.getId(),
                                mediaTask.getId());
                    } else if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
                        healed = writeVoiceoverFailed(record.getId()) || healed;
                        log.info(
                                "接口1 配音卡单自愈为失败终态, audioRecordId={}, mediaTaskId={}", record.getId(), mediaTask.getId());
                    }
                    continue;
                }
                Date createTime = record.getCreateTime();
                long anchor = Math.max(Objects.isNull(createTime) ? 0L : createTime.getTime(), lastDispatchActivity);
                if (anchor > 0L && now - anchor > VOICEOVER_STUCK_MS) {
                    healed = writeVoiceoverFailed(record.getId()) || healed;
                    log.error(
                            "接口1 配音派发丢失自愈为失败终态, audioRecordId={}, createTime={}, userId={}",
                            record.getId(),
                            createTime,
                            userId);
                }
            }
        } catch (Exception ex) {
            log.error("接口1 配音卡单自愈异常, userId={}", userId, ex);
        }
        return healed;
    }

    private Map<Long, RightHandMediaTask> loadAudioMediaTasks(List<RightHandAudioRecord> records) {
        List<Long> recordIds = new ArrayList<>(records.size());
        for (RightHandAudioRecord record : records) {
            recordIds.add(record.getId());
        }
        List<RightHandMediaTask> tasks = rightHandMediaTaskMapper.selectList(Wrappers.<RightHandMediaTask>lambdaQuery()
                .select(
                        RightHandMediaTask::getId,
                        RightHandMediaTask::getStatus,
                        RightHandMediaTask::getOssUrl,
                        RightHandMediaTask::getBizTaskId,
                        RightHandMediaTask::getUserId,
                        RightHandMediaTask::getCreateTime,
                        RightHandMediaTask::getUpdateTime)
                .eq(RightHandMediaTask::getBizTaskType, ComposeConstants.BIZ_TASK_TYPE_AUDIO_RECORD)
                .in(RightHandMediaTask::getBizTaskId, recordIds)
                .orderByAsc(RightHandMediaTask::getId));
        Map<Long, RightHandMediaTask> taskByAudioRecordId = new java.util.HashMap<>();
        for (RightHandMediaTask task : tasks) {
            taskByAudioRecordId.put(task.getBizTaskId(), task);
        }
        return taskByAudioRecordId;
    }

    private boolean writeVoiceoverFailed(Long audioRecordId) {
        LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
        update.eq(RightHandAudioRecord::getId, audioRecordId);
        update.eq(RightHandAudioRecord::getStatus, MediaTaskStatus.PROCESSING.name());
        update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
        update.set(RightHandAudioRecord::getErrorMessage, "配音失败");
        update.set(RightHandAudioRecord::getUpdateTime, new Date());
        return rightHandAudioRecordMapper.update(null, update) > 0;
    }

    private void selfHealComposeNotTriggered(String batchId, List<RightHandAudioRecord> audioRecords, Long userId) {
        try {
            long lastUpdated = 0L;
            RightHandAudioRecord lastRecord = null;
            for (RightHandAudioRecord record : audioRecords) {
                Date anchor = Objects.nonNull(record.getUpdateTime()) ? record.getUpdateTime() : record.getCreateTime();
                if (Objects.nonNull(anchor) && anchor.getTime() >= lastUpdated) {
                    lastUpdated = anchor.getTime();
                    lastRecord = record;
                }
            }
            if (Objects.isNull(lastRecord) || System.currentTimeMillis() - lastUpdated <= VOICEOVER_STUCK_MS) {
                return;
            }
            if (Objects.nonNull(lastRecord.getTtsMediaTaskId())) {
                applicationEventPublisher.publishEvent(
                        new MediaTaskOssPersistedEvent(this, lastRecord.getTtsMediaTaskId(), userId));
                log.info("接口1 合成未触发自愈(重发判齐事件), batchId={}, mediaTaskId={}", batchId, lastRecord.getTtsMediaTaskId());
                return;
            }
            persistVoiceoverBatchFailed(batchId, "合成失败");
            composeBatchStore.markFailed(batchId);
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
            log.error("接口1 合成未触发且无任务关联,自愈为失败, batchId={}", batchId);
        } catch (Exception ex) {
            log.error("接口1 合成未触发自愈异常, batchId={}", batchId, ex);
        }
    }

    private ResolvedSegmentVoice resolveDefaultVoice(
            VoiceoverParam voiceover, Map<Long, ResolvedSegmentVoice> voiceCache) {
        if (Objects.nonNull(voiceover.getVoiceLibraryId())) {
            return resolveVoiceLibrary(voiceover.getVoiceLibraryId(), voiceCache);
        }
        if (Objects.nonNull(voiceover.getVoiceModelId()) && StrUtil.isNotBlank(voiceover.getTimbreCode())) {
            AiModelConfigVo modelConfig = resolveVoiceModel(voiceover.getVoiceModelId());
            return new ResolvedSegmentVoice(
                    modelConfig, voiceover.getTimbreCode(), null, voiceover.getVoiceModelId(), null, null, null, null);
        }
        return null;
    }

    private ResolvedSegmentVoice resolveSegmentVoice(
            VoiceoverParam voiceover,
            int index,
            ResolvedSegmentVoice defaultVoice,
            Map<Long, ResolvedSegmentVoice> voiceCache) {
        List<Long> voiceLibraryIds = voiceover.getVoiceLibraryIds();
        if (Objects.nonNull(voiceLibraryIds)
                && index < voiceLibraryIds.size()
                && Objects.nonNull(voiceLibraryIds.get(index))) {
            return resolveVoiceLibrary(voiceLibraryIds.get(index), voiceCache);
        }
        return defaultVoice;
    }

    private ResolvedSegmentVoice resolveVoiceLibrary(Long voiceLibraryId, Map<Long, ResolvedSegmentVoice> voiceCache) {
        ResolvedSegmentVoice cached = voiceCache.get(voiceLibraryId);
        if (Objects.nonNull(cached)) {
            return cached;
        }
        RightHandAiVoiceLibrary voice = rightHandAiVoiceLibraryService.getById(voiceLibraryId);
        if (Objects.isNull(voice)
                || !Objects.equals(DEL_FLAG_NORMAL, voice.getDelFlag())
                || !Objects.equals(VOICE_STATUS_NORMAL, voice.getStatus())) {
            log.error("接口1 音色库记录不可用, voiceLibraryId={}", voiceLibraryId);
            throw new ServiceException("音色不可用");
        }
        if (Objects.nonNull(voice.getOfflineTime()) && voice.getOfflineTime().getTime() <= System.currentTimeMillis()) {
            log.error("接口1 音色已下架, voiceLibraryId={}, offlineTime={}", voiceLibraryId, voice.getOfflineTime());
            throw new ServiceException("音色已下架");
        }
        if (StrUtil.isBlank(voice.getVoiceCode())) {
            log.error("接口1 音色编码为空, voiceLibraryId={}", voiceLibraryId);
            throw new ServiceException("音色不可用");
        }
        AiModelConfigVo modelConfig = resolveVoiceModel(voice.getModelId());
        ResolvedSegmentVoice resolved = new ResolvedSegmentVoice(
                modelConfig,
                voice.getVoiceCode(),
                voice.getId(),
                voice.getModelId(),
                voice.getLanguage(),
                Objects.isNull(voice.getDefaultPitch())
                        ? null
                        : voice.getDefaultPitch().intValue(),
                voice.getAudioFormat(),
                voice.getSampleRate());
        voiceCache.put(voiceLibraryId, resolved);
        return resolved;
    }

    private RightHandAudioRecord buildAudioRecord(
            VoiceoverScope scope,
            RightHandGenRecord genRecord,
            ResolvedSegmentVoice segmentVoice,
            String ttsText,
            Long userId,
            String composeBatchId) {
        RightHandAudioRecord record = new RightHandAudioRecord();
        record.setUserId(userId);
        record.setProjectId(scope.projectId());
        record.setEpisodeId(scope.episodeId());
        record.setStoryboardId(genRecord.getStoryboardId());
        record.setAudioSource(AUDIO_SOURCE_AI);
        record.setTtsText(ttsText);
        record.setVoiceModelId(segmentVoice.voiceModelId);
        record.setVoiceLibraryId(segmentVoice.voiceLibraryId);
        record.setTimbreCode(segmentVoice.voiceCode);
        record.setEnableLipSync(0);
        record.setStatus(MediaTaskStatus.PROCESSING.name());
        record.setComposeBatchId(composeBatchId);
        record.setDelFlag(DEL_FLAG_NORMAL);
        record.setCreateBy(String.valueOf(userId));
        record.setCreateTime(new Date());
        return record;
    }

    private boolean dispatchVoiceover(
            RightHandAudioRecord audioRecord, String ttsText, ResolvedSegmentVoice voice, Long userId) {
        if (composeBatchStore.isFailed(audioRecord.getComposeBatchId())) {
            return false;
        }
        MediaAudioGenerateRequest mediaReq = new MediaAudioGenerateRequest();
        mediaReq.setUserId(userId);
        mediaReq.setProjectId(audioRecord.getProjectId());
        mediaReq.setEpisodeId(audioRecord.getEpisodeId());
        mediaReq.setModelName(voice.modelConfig.getModelCode());
        mediaReq.setCapabilityCode(voice.modelConfig.getCapabilityCode());
        mediaReq.setTtsText(ttsText);
        mediaReq.setVoiceCode(voice.voiceCode);
        mediaReq.setLanguage(voice.language);
        mediaReq.setPitch(voice.defaultPitch);
        mediaReq.setAudioFormat(voice.audioFormat);
        mediaReq.setSampleRate(voice.sampleRate);
        mediaReq.setBizTaskId(audioRecord.getId());
        mediaReq.setBizTaskType(ComposeConstants.BIZ_TASK_TYPE_AUDIO_RECORD);
        try {
            return Boolean.TRUE.equals(batchParentSubmissionGuard.execute(
                    voiceoverSubmissionScope(audioRecord.getComposeBatchId()), () -> {
                        if (!isVoiceoverSubmissionActive(audioRecord, userId)) {
                            return Boolean.FALSE;
                        }
                        mediaGenerationService.generateAudio(mediaReq);
                        return Boolean.TRUE;
                    }));
        } catch (Exception ex) {
            log.error("接口1 配音提交失败, audioRecordId={}", audioRecord.getId(), ex);
            LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
            update.eq(RightHandAudioRecord::getId, audioRecord.getId());
            update.eq(RightHandAudioRecord::getStatus, MediaTaskStatus.PROCESSING.name());
            update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
            update.set(RightHandAudioRecord::getErrorMessage, "配音失败");
            update.set(RightHandAudioRecord::getUpdateBy, String.valueOf(userId));
            update.set(RightHandAudioRecord::getUpdateTime, new Date());
            rightHandAudioRecordMapper.update(null, update);
            composeBatchStore.markFailed(audioRecord.getComposeBatchId());
            composeBatchSlotCoordinator.releaseVoiceover(audioRecord.getComposeBatchId());
            return false;
        }
    }

    private boolean isVoiceoverSubmissionActive(RightHandAudioRecord audioRecord, Long userId) {
        if (Objects.isNull(audioRecord)
                || Objects.isNull(audioRecord.getId())
                || StrUtil.isBlank(audioRecord.getComposeBatchId())
                || composeBatchStore.isFailed(audioRecord.getComposeBatchId())) {
            return false;
        }
        Long active = rightHandAudioRecordMapper.selectCount(Wrappers.<RightHandAudioRecord>lambdaQuery()
                .eq(RightHandAudioRecord::getId, audioRecord.getId())
                .eq(RightHandAudioRecord::getComposeBatchId, audioRecord.getComposeBatchId())
                .eq(RightHandAudioRecord::getUserId, userId)
                .eq(RightHandAudioRecord::getStatus, MediaTaskStatus.PROCESSING.name())
                .eq(RightHandAudioRecord::getDelFlag, DEL_FLAG_NORMAL));
        return Objects.nonNull(active) && active == 1L;
    }

    private void registerVoiceoverDispatch(List<VoiceoverDispatchJob> jobs, Long userId) {
        if (CollectionUtil.isEmpty(jobs)) {
            return;
        }
        Runnable dispatchSequentially = () -> {
            for (int index = 0; index < jobs.size(); index++) {
                VoiceoverDispatchJob job = jobs.get(index);
                if (composeBatchStore.isFailed(job.audioRecord.getComposeBatchId())) {
                    closeUndispatchedVoiceovers(jobs.subList(index, jobs.size()), userId);
                    break;
                }
                if (!dispatchVoiceover(job.audioRecord, job.ttsText, job.voice, userId)) {
                    closeUndispatchedVoiceovers(jobs.subList(index + 1, jobs.size()), userId);
                    break;
                }
            }
        };
        Runnable dispatchAll = () -> {
            try {
                threadPoolTaskExecutor.execute(dispatchSequentially);
            } catch (Exception rejectEx) {
                log.error("接口1 配音派发被线程池拒绝, jobs={}", jobs.size(), rejectEx);
                markVoiceoverDispatchRejected(jobs, userId);
            }
        };
        if (TransactionSynchronizationManager.isSynchronizationActive()) {
            TransactionSynchronizationManager.registerSynchronization(new TransactionSynchronization() {
                @Override
                public void afterCommit() {
                    dispatchAll.run();
                }
            });
        } else {
            dispatchAll.run();
        }
    }

    private void markVoiceoverDispatchRejected(List<VoiceoverDispatchJob> jobs, Long userId) {
        List<Long> audioRecordIds = jobs.stream()
                .map(job -> job.audioRecord.getId())
                .filter(Objects::nonNull)
                .toList();
        if (CollectionUtil.isEmpty(audioRecordIds)) {
            return;
        }
        try {
            LambdaUpdateWrapper<RightHandAudioRecord> update = new LambdaUpdateWrapper<>();
            update.in(RightHandAudioRecord::getId, audioRecordIds);
            update.eq(RightHandAudioRecord::getStatus, MediaTaskStatus.PROCESSING.name());
            update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
            update.set(RightHandAudioRecord::getErrorMessage, "提交失败");
            update.set(RightHandAudioRecord::getUpdateBy, String.valueOf(userId));
            update.set(RightHandAudioRecord::getUpdateTime, new Date());
            rightHandAudioRecordMapper.update(null, update);
            String batchId = jobs.get(0).audioRecord.getComposeBatchId();
            composeBatchStore.markFailed(batchId);
            composeBatchSlotCoordinator.releaseVoiceover(batchId);
        } catch (Exception ex) {
            log.error("接口1 配音派发拒绝收口失败, audioRecordIds={}", audioRecordIds, ex);
        }
    }

    private void closeUndispatchedVoiceovers(List<VoiceoverDispatchJob> jobs, Long userId) {
        List<Long> audioRecordIds = jobs.stream()
                .map(job -> job.audioRecord.getId())
                .filter(Objects::nonNull)
                .toList();
        if (CollectionUtil.isEmpty(audioRecordIds)) {
            return;
        }
        LambdaUpdateWrapper<RightHandAudioRecord> update = Wrappers.lambdaUpdate();
        update.in(RightHandAudioRecord::getId, audioRecordIds);
        update.eq(RightHandAudioRecord::getStatus, MediaTaskStatus.PROCESSING.name());
        update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
        update.set(RightHandAudioRecord::getErrorMessage, "提交失败");
        update.set(RightHandAudioRecord::getUpdateBy, String.valueOf(userId));
        update.set(RightHandAudioRecord::getUpdateTime, new Date());
        rightHandAudioRecordMapper.update(null, update);
    }

    private void persistVoiceoverBatchFailed(String batchId, String errorMessage) {
        LambdaUpdateWrapper<RightHandAudioRecord> update = Wrappers.lambdaUpdate();
        update.eq(RightHandAudioRecord::getComposeBatchId, batchId);
        update.set(RightHandAudioRecord::getStatus, MediaTaskStatus.FAILED.name());
        update.set(RightHandAudioRecord::getErrorMessage, errorMessage);
        update.set(RightHandAudioRecord::getUpdateTime, new Date());
        rightHandAudioRecordMapper.update(null, update);
    }

    private ComposeCommand buildExportCommand(
            EpisodeExportRequest request, RightHandEpisodeEditor editor, Long userId, String aspectRatio) {
        ComposeCommand command = new ComposeCommand();
        command.setUserId(userId);
        command.setProjectId(Objects.nonNull(request.getProjectId()) ? request.getProjectId() : editor.getProjectId());
        command.setEpisodeId(Objects.nonNull(request.getEpisodeId()) ? request.getEpisodeId() : editor.getEpisodeId());
        command.setResolution(request.getResolution());
        command.setAspectRatio(aspectRatio);
        command.setAlignStrategy(ComposeConstants.ALIGN_STRATEGY_AUDIO);
        command.setGlobalBgmUrl(
                StrUtil.isBlank(request.getGlobalBgmUrl())
                        ? null
                        : mediaUrlResolver.toFullUrl(request.getGlobalBgmUrl()));
        command.setCallbackCategory(ComposeConstants.CALLBACK_EPISODE_EDITOR);
        command.setCallbackRecordId(editor.getId());

        List<ComposeGroup> groups = new ArrayList<>();
        for (ComposeGroupDto dto : request.getGroups()) {
            ComposeGroup group = new ComposeGroup();
            group.setVideoUrls(toFullUrls(dto.getVideoUrls()));
            group.setVideoDurations(dto.getVideoDurations());
            group.setAudioUrls(toFullUrls(dto.getAudioUrls()));
            group.setAudioDurations(dto.getAudioDurations());
            group.setSubtitle(DialogueSubtitleFormatter.format(dto.getSubtitle()));
            group.setSubtitleCues(dto.getSubtitleCues());
            group.setBgmUrl(StrUtil.isBlank(dto.getBgmUrl()) ? null : mediaUrlResolver.toFullUrl(dto.getBgmUrl()));
            groups.add(group);
        }
        command.setGroups(groups);
        return command;
    }

    private List<String> toFullUrls(List<String> urls) {
        if (CollectionUtil.isEmpty(urls)) {
            return urls;
        }
        List<String> result = new ArrayList<>(urls.size());
        for (String url : urls) {
            result.add(mediaUrlResolver.toFullUrl(url));
        }
        return result;
    }
}
