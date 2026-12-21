package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.billing.service.BillingQuoteAssembler;
import cn.tolim.righthand.application.core.billing.vo.BillingQuoteVO;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.compose.ComposeConstants;
import cn.tolim.righthand.application.core.compose.domain.ComposeCommand;
import cn.tolim.righthand.application.core.compose.domain.ComposeGroup;
import cn.tolim.righthand.application.core.compose.domain.ComposeSubmitResult;
import cn.tolim.righthand.application.core.compose.service.CoreComposeService;
import cn.tolim.righthand.application.core.enums.CreationStepEnum;
import cn.tolim.righthand.application.core.enums.GenTypeEnum;
import cn.tolim.righthand.application.core.media.enums.MediaTaskStatus;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiModel;
import cn.tolim.righthand.application.core.platform.domain.RightHandAiVoiceLibrary;
import cn.tolim.righthand.application.core.platform.domain.RightHandAudioRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandGenRecord;
import cn.tolim.righthand.application.core.platform.domain.RightHandRolePropScene;
import cn.tolim.righthand.application.core.platform.domain.RightHandRoleVoiceBinding;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiModelService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAiVoiceLibraryService;
import cn.tolim.righthand.application.core.platform.service.IRightHandAudioRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandGenRecordService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRolePropSceneService;
import cn.tolim.righthand.application.core.platform.service.IRightHandRoleVoiceBindingService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.dto.AssetExtractTaskVO;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskLogicalType;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardAudioReferenceResolver.DialogueSegment;
import cn.tolim.righthand.application.core.rps.resolver.StoryboardImageReferenceResolver;
import cn.tolim.righthand.application.core.rps.service.IAssetExtractService;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.application.core.step.service.ICreationStepService;
import cn.tolim.righthand.application.core.storyboard.dto.GenerateAudioRequest;
import cn.tolim.righthand.application.core.storyboard.dto.SetFinalSelectionRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardAudioBatchRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardAudioBatchService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardWorkbenchService;
import cn.tolim.righthand.application.core.storyboard.vo.AudioTaskVO;
import cn.tolim.righthand.application.core.voice.util.DialogueTextSanitizer;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.scheduling.concurrent.ThreadPoolTaskExecutor;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StoryboardAudioBatchServiceImpl implements IStoryboardAudioBatchService {

    private static final String TASK_TYPE_AUDIO_BATCH = "storyboard_audio_generate";

    private static final String SSE_STAGE = "storyboard_audio_generate";

    private static final String TASK_STATUS_PENDING = "PENDING";
    private static final String TASK_STATUS_PROCESSING = "PROCESSING";
    private static final String TASK_STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String TASK_STATUS_FAILED = "FAILED";
    private static final String TASK_STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_STATUS_CANCELLED = "CANCELLED";

    private static final int MAX_BATCH_SIZE = 50;

    private static final String ACCEPT_LOCK_PREFIX = "storyboard:audio:batch:accept:";

    private static final long ACCEPT_LOCK_WAIT_SECONDS = 3L;

    private static final long POLL_INTERVAL_MS = 5000L;

    private static final int AUDIO_WAIT_MAX_TIMES = 12;

    private static final int COMPOSE_POLL_MAX_TIMES = 240;

    private static final int GEN_RECORD_WAIT_MAX_TIMES = 6;

    private static final long GEN_RECORD_WAIT_INTERVAL_MS = 2000L;

    private static final int PROGRESS_DUB_BASE = 5;
    private static final int PROGRESS_DUB_SPAN = 55;
    private static final int PROGRESS_COMPOSE_BASE = 60;
    private static final int PROGRESS_COMPOSE_SPAN = 40;

    private static final String RECORD_TYPE_VIDEO = "video";

    private static final double MS_PER_SECOND = 1000.0;

    private static final double ESTIMATED_CHARS_PER_SECOND = 4.5;

    private static final String DEL_FLAG_NORMAL = "0";

    private static final String STATUS_NORMAL = "0";

    private static final String ASSET_TYPE_CHARACTER = "character";

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    @Resource
    private IRightHandStoryboardService rightHandStoryboardService;

    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private IRightHandAudioRecordService rightHandAudioRecordService;

    @Resource
    private IRightHandGenRecordService rightHandGenRecordService;

    @Resource
    private IRightHandMediaTaskService mediaTaskService;

    @Resource
    private IRightHandRolePropSceneService rpsService;

    @Resource
    private IRightHandRoleVoiceBindingService roleVoiceBindingService;

    @Resource
    private IRightHandAiVoiceLibraryService rightHandAiVoiceLibraryService;

    @Resource
    private IRightHandAiModelService rightHandAiModelService;

    @Resource
    private IStoryboardWorkbenchService storyboardWorkbenchService;

    @Resource
    private BillingQuoteAssembler billingQuoteAssembler;

    @Resource
    private ICreationStepService creationStepService;

    @Resource
    private StoryboardAudioReferenceResolver audioReferenceResolver;

    @Resource
    private AssetExtractSseManager sseManager;

    @Resource
    private CoreComposeService coreComposeService;

    @Resource
    private MediaUrlResolver mediaUrlResolver;

    @Resource
    private IAssetExtractService assetExtractService;

    @Resource
    private BatchTaskSlotService batchTaskSlotService;

    @Resource
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Resource
    private ThreadPoolTaskExecutor threadPoolTaskExecutor;

    @Resource
    private RedissonClient redissonClient;

    private static final class ItemContext {
        Long storyboardId;
        Long originalVideoRecordId;
        RightHandGenRecord originalVideoRecord;
        Long audioRecordId;
        Long composeMediaTaskId;
        Long dubbedVideoRecordId;
        String dubbedVideoUrl;
        List<String> speakerRoles;
        Long voiceLibraryId;
        String status;
        String errorMessage;

        boolean finished() {
            return Objects.nonNull(status);
        }
    }

    @Override
    public AssetExtractTaskVO batchGenerateAudio(StoryboardAudioBatchRequest request, Long userId) {
        if (Objects.isNull(request)
                || Objects.isNull(request.getProjectId())
                || Objects.isNull(request.getEpisodeId())
                || Objects.isNull(userId)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.1", userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();

        if (!ComposeConstants.isValidResolution(request.getResolution())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.2",
                    request.getResolution()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.2"));
        }
        assertFallbackVoicePaired(request.getVoiceLibraryId(), request.getVoiceModelId(), request.getTimbreCode());

        return acceptBatchWithLock(request, userId, projectId, episodeId);
    }

    @Override
    public BillingQuoteVO quoteBatchAudio(StoryboardAudioBatchRequest request, Long userId) {
        AudioBatchBillingPlan plan = prepareAudioBatchBillingPlan(request, userId);
        List<BillingQuoteVO> items = new ArrayList<>();
        for (RightHandStoryboard storyboard : plan.targets()) {
            List<DialogueSegment> segments = audioReferenceResolver.parse(storyboard.getDialogueText());
            Map<Integer, Long> voiceBySegment = plan.voiceByStoryboardSegment().get(storyboard.getId());
            for (DialogueSegment segment : segments) {
                Long boundVoiceLibraryId =
                        Objects.isNull(voiceBySegment) ? null : voiceBySegment.get(segment.getIndex());
                items.add(storyboardWorkbenchService.quoteAudio(
                        buildSegmentAudioRequest(request, storyboard, segment.getText(), boundVoiceLibraryId), userId));
            }
        }
        return billingQuoteAssembler.aggregate("STORYBOARD_AUDIO_BATCH", items);
    }

    private AudioBatchBillingPlan prepareAudioBatchBillingPlan(StoryboardAudioBatchRequest request, Long userId) {
        if (request == null || request.getProjectId() == null || request.getEpisodeId() == null || userId == null) {
            throw new ServiceException(Messages.get(
                    "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
        }
        if (!ComposeConstants.isValidResolution(request.getResolution())) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.2"));
        }
        assertFallbackVoicePaired(request.getVoiceLibraryId(), request.getVoiceModelId(), request.getTimbreCode());
        Long projectId = request.getProjectId();
        Long episodeId = request.getEpisodeId();
        creationStepService.checkStepUnlocked(projectId, episodeId, userId, CreationStepEnum.AUDIO.getValue());

        List<RightHandStoryboard> targets = loadDialogueStoryboards(request, userId);
        if (CollectionUtil.isEmpty(targets)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.1"));
        }
        if (!Boolean.TRUE.equals(request.getOverwrite())) {
            Set<Long> dubbedStoryboardIds = loadDubbedStoryboardIds(targets, userId);
            targets = targets.stream()
                    .filter(s -> !dubbedStoryboardIds.contains(s.getId()))
                    .collect(Collectors.toList());
            if (CollectionUtil.isEmpty(targets)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.2"));
            }
        }
        if (targets.size() > MAX_BATCH_SIZE) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.16"));
        }

        Map<Long, RightHandGenRecord> finalVideos = loadAndValidateFinalVideos(targets, userId);
        Map<Long, Map<Integer, Long>> voiceBySegment =
                resolveSegmentVoiceBindings(targets, projectId, episodeId, userId);
        Map<Long, Long> voiceByStoryboard = firstVoiceByStoryboard(voiceBySegment);
        boolean hasFallback = request.getVoiceLibraryId() != null
                || (request.getVoiceModelId() != null && StrUtil.isNotBlank(request.getTimbreCode()));
        List<Long> unresolved = findUnresolvedStoryboards(targets, voiceBySegment);
        if (!hasFallback && CollectionUtil.isNotEmpty(unresolved)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.3"));
        }
        String representativeModelCode =
                validateVoicesUsable(allVoiceBindings(voiceBySegment), request.getVoiceLibraryId());
        if (StrUtil.isBlank(representativeModelCode)) {
            representativeModelCode = resolveFallbackModelCode(request.getVoiceModelId());
        }
        if (StrUtil.isBlank(representativeModelCode)) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.22"));
        }
        return new AudioBatchBillingPlan(
                List.copyOf(targets),
                Map.copyOf(finalVideos),
                copyNestedVoiceMap(voiceBySegment),
                Map.copyOf(voiceByStoryboard),
                representativeModelCode);
    }

    private Map<Long, Map<Integer, Long>> copyNestedVoiceMap(Map<Long, Map<Integer, Long>> source) {
        Map<Long, Map<Integer, Long>> copy = new LinkedHashMap<>();
        source.forEach((key, value) -> copy.put(key, Map.copyOf(value)));
        return Map.copyOf(copy);
    }

    private record AudioBatchBillingPlan(
            List<RightHandStoryboard> targets,
            Map<Long, RightHandGenRecord> finalVideoByStoryboardId,
            Map<Long, Map<Integer, Long>> voiceByStoryboardSegment,
            Map<Long, Long> voiceByStoryboardId,
            String representativeModelCode) {}

    private AssetExtractTaskVO acceptBatchWithLock(
            StoryboardAudioBatchRequest request, Long userId, Long projectId, Long episodeId) {
        String lockKey = ACCEPT_LOCK_PREFIX + userId + ":" + projectId + ":" + episodeId;
        RLock lock = redissonClient.getLock(lockKey);
        boolean locked = false;
        try {
            locked = lock.tryLock(ACCEPT_LOCK_WAIT_SECONDS, TimeUnit.SECONDS);
            if (!locked) {
                RightHandExtractTask active = findActiveTask(projectId, episodeId, userId);
                if (Objects.nonNull(active)) {
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
                }
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.3",
                        projectId,
                        episodeId,
                        userId));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.4"));
            }
            return acceptBatchLocked(request, userId, projectId, episodeId);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.4",
                    projectId,
                    episodeId,
                    userId));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.4"));
        } catch (ServiceException ex) {
            throw ex;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.5",
                            projectId,
                            episodeId,
                            userId),
                    ex);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        } finally {
            if (locked && lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        }
    }

    private AssetExtractTaskVO acceptBatchLocked(
            StoryboardAudioBatchRequest request, Long userId, Long projectId, Long episodeId) {
        RightHandExtractTask active = findActiveTask(projectId, episodeId, userId);
        if (Objects.nonNull(active)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6",
                    active.getId(),
                    projectId,
                    episodeId));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.14"));
        }

        AudioBatchBillingPlan plan = prepareAudioBatchBillingPlan(request, userId);
        List<RightHandStoryboard> targets = plan.targets();
        Map<Long, RightHandGenRecord> finalVideoByStoryboardId = plan.finalVideoByStoryboardId();
        Map<Long, Map<Integer, Long>> voiceByStoryboardSegment = plan.voiceByStoryboardSegment();
        Map<Long, Long> voiceByStoryboardId = plan.voiceByStoryboardId();
        String representativeModelCode = plan.representativeModelCode();
        BatchTaskSlotReservation slotReservation = batchTaskSlotService.acquireTaskSlots(
                projectId, episodeId, List.of(BatchTaskLogicalType.STORYBOARD_AUDIO_GENERATE));

        RightHandExtractTask task = new RightHandExtractTask();
        try {
            task.setProjectId(projectId);
            task.setEpisodeId(episodeId);
            task.setUserId(userId);
            task.setTaskType(TASK_TYPE_AUDIO_BATCH);
            task.setStatus(TASK_STATUS_PENDING);
            task.setBillingTraceId(java.util.UUID.randomUUID().toString().replace("-", ""));
            task.setModelCode(representativeModelCode);
            task.setTotalCount(targets.size());
            task.setInputSnapshot(buildInputSnapshot(
                    request, targets, voiceByStoryboardId, finalVideoByStoryboardId, slotReservation));
            task.setDelFlag(DEL_FLAG_NORMAL);
            task.setCreateTime(DateUtils.getNowDate());
            task.setCreateBy(String.valueOf(userId));
            task.setUpdateTime(DateUtils.getNowDate());
            task.setUpdateBy(String.valueOf(userId));
            extractTaskService.save(task);
        } catch (RuntimeException ex) {
            batchTaskSlotService.release(slotReservation);
            throw ex;
        }
        Long taskId = task.getId();

        List<RightHandStoryboard> finalTargets = targets;
        try {
            threadPoolTaskExecutor.execute(() -> executeBatch(
                    taskId,
                    request,
                    finalTargets,
                    voiceByStoryboardId,
                    voiceByStoryboardSegment,
                    finalVideoByStoryboardId,
                    userId));
        } catch (Exception rejectEx) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7",
                            taskId),
                    rejectEx);
            failTask(taskId, Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }

        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.8",
                taskId,
                projectId,
                episodeId,
                targets.size()));
        return AssetExtractTaskVO.builder()
                .taskId(taskId)
                .status(TASK_STATUS_PENDING)
                .totalCount(targets.size())
                .build();
    }

    private void executeBatch(
            Long taskId,
            StoryboardAudioBatchRequest request,
            List<RightHandStoryboard> targets,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, Map<Integer, Long>> voiceByStoryboardSegment,
            Map<Long, RightHandGenRecord> finalVideoByStoryboardId,
            Long userId) {
        boolean started = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                .eq(RightHandExtractTask::getId, taskId)
                .eq(RightHandExtractTask::getStatus, TASK_STATUS_PENDING)
                .set(RightHandExtractTask::getStatus, TASK_STATUS_PROCESSING)
                .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate()));
        if (!started) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.9", taskId));
            return;
        }
        assetExtractService.markTaskProcessing(taskId);
        try {
            int total = targets.size();
            List<ItemContext> items = new ArrayList<>(total);

            for (int i = 0; i < total; i++) {
                if (stopAudioBatchIfCancelled(taskId)) {
                    return;
                }
                RightHandStoryboard storyboard = targets.get(i);
                ItemContext ctx = new ItemContext();
                ctx.storyboardId = storyboard.getId();
                RightHandGenRecord originalVideo = finalVideoByStoryboardId.get(storyboard.getId());
                ctx.originalVideoRecord = originalVideo;
                ctx.originalVideoRecordId = Objects.isNull(originalVideo) ? null : originalVideo.getId();
                ctx.speakerRoles = resolveSpeakerRoles(storyboard.getDialogueText());
                Long boundVoice = voiceByStoryboardId.get(storyboard.getId());
                ctx.voiceLibraryId = Objects.nonNull(boundVoice) ? boundVoice : request.getVoiceLibraryId();
                items.add(ctx);
                try {
                    List<RightHandAudioRecord> audioRecords = dubSegments(
                            taskId, request, storyboard, voiceByStoryboardSegment.get(storyboard.getId()), userId);
                    ctx.audioRecordId = audioRecords.get(0).getId();
                    if (stopAudioBatchIfCancelled(taskId)) {
                        return;
                    }
                    ctx.composeMediaTaskId =
                            submitDubCompose(taskId, storyboard, originalVideo, audioRecords, request, userId);
                } catch (Exception e) {
                    if (stopAudioBatchIfCancelled(taskId)) {
                        return;
                    }
                    String rawReason = e instanceof ServiceException serviceException
                            ? StrUtil.blankToDefault(serviceException.getDetailMessage(), serviceException.getMessage())
                            : e.getMessage();
                    String reason = TaskErrorPresentation.toUserMessage(
                            rawReason,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
                    ctx.status = TASK_STATUS_FAILED;
                    ctx.errorMessage = reason;
                    log.error(
                            Messages.get(
                                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.10",
                                    taskId,
                                    storyboard.getId(),
                                    rawReason),
                            e);
                }
                writeResultData(taskId, TASK_STATUS_PROCESSING, items, null);
                int progress = PROGRESS_DUB_BASE + (i + 1) * PROGRESS_DUB_SPAN / total;
                sseManager.sendProgress(taskId, SSE_STAGE, progress, String.format("配音中 %d/%d", i + 1, total));
            }

            if (stopAudioBatchIfCancelled(taskId)) {
                return;
            }
            awaitComposeAndSwitch(taskId, items, userId, total);
            if (stopAudioBatchIfCancelled(taskId)) {
                return;
            }

            long succeeded = items.stream()
                    .filter(it -> TASK_STATUS_SUCCEEDED.equals(it.status))
                    .count();
            long failed = total - succeeded;
            String firstFailureMessage = items.stream()
                    .map(it -> it.errorMessage)
                    .filter(StrUtil::isNotBlank)
                    .findFirst()
                    .orElse("配音失败");
            String finalStatus;
            String errorMessage = null;
            if (failed == 0) {
                finalStatus = TASK_STATUS_SUCCEEDED;
            } else if (succeeded > 0) {
                finalStatus = TASK_STATUS_PARTIAL_FAILED;
                errorMessage = String.format("%d 条配音失败", failed);
            } else {
                finalStatus = TASK_STATUS_FAILED;
                errorMessage = firstFailureMessage;
            }
            writeResultData(taskId, finalStatus, items, errorMessage);

            Map<String, Object> payload = new LinkedHashMap<>();
            payload.put("totalCount", total);
            payload.put("successCount", (int) succeeded);
            payload.put("failCount", (int) failed);
            payload.put("items", toItemMaps(items));
            if (TASK_STATUS_SUCCEEDED.equals(finalStatus)) {
                sseManager.sendComplete(taskId, payload);
            } else if (TASK_STATUS_PARTIAL_FAILED.equals(finalStatus)) {
                sseManager.sendPartialFailed(taskId, payload, errorMessage);
            } else {
                sseManager.sendError(taskId, errorMessage);
            }
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.11",
                    taskId,
                    total,
                    succeeded,
                    failed,
                    finalStatus));
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.12",
                            taskId),
                    ex);
            failTask(
                    taskId,
                    Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
            try {
                sseManager.sendError(
                        taskId,
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
            } catch (Exception ignore) {
            }
        } finally {
            assetExtractService.deactivateTaskProcessingHeartbeat(taskId);
        }
    }

    private List<RightHandAudioRecord> dubSegments(
            Long taskId,
            StoryboardAudioBatchRequest request,
            RightHandStoryboard storyboard,
            Map<Integer, Long> voiceBySegment,
            Long userId) {
        List<DialogueSegment> segments = audioReferenceResolver.parse(storyboard.getDialogueText());
        if (CollectionUtil.isEmpty(segments)) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.13",
                    storyboard.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.5"));
        }
        List<RightHandAudioRecord> records = new ArrayList<>(segments.size());
        for (DialogueSegment segment : segments) {
            if (stopAudioBatchIfCancelled(taskId)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            }
            Long boundVoiceLibraryId = Objects.isNull(voiceBySegment) ? null : voiceBySegment.get(segment.getIndex());
            records.add(dubSegment(taskId, request, storyboard, segment.getText(), boundVoiceLibraryId, userId));
        }
        return records;
    }

    private RightHandAudioRecord dubSegment(
            Long taskId,
            StoryboardAudioBatchRequest request,
            RightHandStoryboard storyboard,
            String dialogueText,
            Long boundVoiceLibraryId,
            Long userId) {
        if (stopAudioBatchIfCancelled(taskId)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
        }
        GenerateAudioRequest single = buildSegmentAudioRequest(request, storyboard, dialogueText, boundVoiceLibraryId);
        String executionTraceId = requireAudioSubmissionTrace(taskId);
        AudioTaskVO vo = batchParentSubmissionGuard.executeManagedTask(taskId, executionTraceId, () -> {
            requireAudioSubmissionActive(taskId);
            return storyboardWorkbenchService.generateAudioForParent(single, userId, taskId, executionTraceId);
        });
        if (Objects.isNull(vo) || Objects.isNull(vo.getId())) {
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.14",
                    storyboard.getId()));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
        }
        for (int i = 0; i <= AUDIO_WAIT_MAX_TIMES; i++) {
            if (stopAudioBatchIfCancelled(taskId)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            }
            RightHandAudioRecord record = rightHandAudioRecordService.getById(vo.getId());
            if (Objects.isNull(record)) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.15",
                        storyboard.getId(),
                        vo.getId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
            }
            if (MediaTaskStatus.FAILED.name().equals(record.getStatus())) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.16",
                        storyboard.getId(),
                        vo.getId(),
                        record.getErrorMessage()));
                throw TaskErrorPresentation.toServiceException(
                        record.getErrorMessage(),
                        Messages.get(
                                "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
            }
            if (MediaTaskStatus.SUCCEEDED.name().equals(record.getStatus())
                    && StrUtil.isNotBlank(record.getAudioUrl())) {
                return record;
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.7"));
            }
            if (stopAudioBatchIfCancelled(taskId)) {
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
            }
        }
        log.error(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.17",
                storyboard.getId(),
                vo.getId()));
        throw new ServiceException(
                Messages.get("error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.8"));
    }

    private GenerateAudioRequest buildSegmentAudioRequest(
            StoryboardAudioBatchRequest request,
            RightHandStoryboard storyboard,
            String dialogueText,
            Long boundVoiceLibraryId) {
        GenerateAudioRequest single = new GenerateAudioRequest();
        single.setStoryboardId(storyboard.getId());
        single.setTtsText(dialogueText);
        if (Objects.nonNull(boundVoiceLibraryId)) {
            single.setVoiceLibraryId(boundVoiceLibraryId);
        } else if (Objects.nonNull(request.getVoiceLibraryId())) {
            single.setVoiceLibraryId(request.getVoiceLibraryId());
        } else {
            single.setVoiceModelId(request.getVoiceModelId());
            single.setTimbreCode(request.getTimbreCode());
        }
        single.setEmotion(request.getEmotion());
        single.setEmotionScale(request.getEmotionScale());
        single.setSpeechRate(request.getSpeechRate());
        single.setLoudnessRate(request.getLoudnessRate());
        single.setPitch(request.getPitch());
        return single;
    }

    private Long submitDubCompose(
            Long taskId,
            RightHandStoryboard storyboard,
            RightHandGenRecord originalVideo,
            List<RightHandAudioRecord> audioRecords,
            StoryboardAudioBatchRequest request,
            Long userId) {
        double videoSeconds = originalVideo.getVideoDuration().doubleValue();
        ComposeGroup group = new ComposeGroup();
        List<String> videoUrls = new ArrayList<>();
        videoUrls.add(mediaUrlResolver.toFullUrl(originalVideo.getFileUrl()));
        group.setVideoUrls(videoUrls);
        List<Double> videoDurations = new ArrayList<>();
        videoDurations.add(videoSeconds);
        group.setVideoDurations(videoDurations);
        List<String> audioUrls = new ArrayList<>();
        List<Double> audioDurations = new ArrayList<>();
        double remainingSeconds = videoSeconds;
        for (RightHandAudioRecord audioRecord : audioRecords) {
            audioUrls.add(mediaUrlResolver.toFullUrl(audioRecord.getAudioUrl()));
            Double audioSeconds = Objects.isNull(audioRecord.getDurationMs())
                    ? estimateAudioSeconds(audioRecord)
                    : audioRecord.getDurationMs() / MS_PER_SECOND;
            double effectiveSeconds = Math.min(audioSeconds, remainingSeconds);
            audioDurations.add(effectiveSeconds);
            remainingSeconds = Math.max(0D, remainingSeconds - effectiveSeconds);
            if (remainingSeconds <= 0D) {
                break;
            }
        }
        group.setAudioUrls(audioUrls);
        group.setAudioDurations(audioDurations);

        ComposeCommand command = new ComposeCommand();
        List<ComposeGroup> groups = new ArrayList<>();
        groups.add(group);
        command.setGroups(groups);
        command.setUserId(userId);
        command.setProjectId(storyboard.getProjectId());
        command.setEpisodeId(storyboard.getEpisodeId());
        command.setResolution(request.getResolution());
        command.setCallbackCategory(ComposeConstants.CALLBACK_GEN_RECORD);
        command.setCallbackRecordId(storyboard.getId());
        command.setParentTaskId(taskId);
        command.setComposeBatchId("adub_" + taskId + "_" + storyboard.getId());
        String executionTraceId = requireAudioSubmissionTrace(taskId);
        command.setParentExecutionTraceId(executionTraceId);
        ComposeSubmitResult submit = batchParentSubmissionGuard.executeManagedTask(taskId, executionTraceId, () -> {
            requireAudioSubmissionActive(taskId);
            return coreComposeService.compose(command);
        });
        return submit.getMediaTaskId();
    }

    private double estimateAudioSeconds(RightHandAudioRecord audioRecord) {
        int textLength = StrUtil.length(audioRecord.getTtsText());
        return Math.max(1D, Math.ceil(textLength / ESTIMATED_CHARS_PER_SECOND));
    }

    private void awaitComposeAndSwitch(Long taskId, List<ItemContext> items, Long userId, int total) {
        for (int round = 0; round < COMPOSE_POLL_MAX_TIMES; round++) {
            if (stopAudioBatchIfCancelled(taskId)) {
                return;
            }
            List<ItemContext> pending =
                    items.stream().filter(it -> !it.finished()).collect(Collectors.toList());
            if (pending.isEmpty()) {
                return;
            }
            try {
                Thread.sleep(POLL_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                log.warn(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.18", taskId));
                return;
            }
            if (stopAudioBatchIfCancelled(taskId)) {
                return;
            }
            Set<Long> mediaTaskIds = pending.stream()
                    .map(it -> it.composeMediaTaskId)
                    .filter(Objects::nonNull)
                    .collect(Collectors.toSet());
            Map<Long, RightHandMediaTask> taskById = new HashMap<>();
            if (CollectionUtil.isNotEmpty(mediaTaskIds)) {
                List<RightHandMediaTask> tasks = mediaTaskService.list(new LambdaQueryWrapper<RightHandMediaTask>()
                        .select(
                                RightHandMediaTask::getId, RightHandMediaTask::getStatus,
                                RightHandMediaTask::getOssUrl, RightHandMediaTask::getProviderTaskId,
                                RightHandMediaTask::getModelName, RightHandMediaTask::getErrorMessage)
                        .in(RightHandMediaTask::getId, mediaTaskIds));
                for (RightHandMediaTask t : tasks) {
                    taskById.put(t.getId(), t);
                }
            }
            for (ItemContext ctx : pending) {
                if (stopAudioBatchIfCancelled(taskId)) {
                    return;
                }
                RightHandMediaTask mediaTask =
                        Objects.isNull(ctx.composeMediaTaskId) ? null : taskById.get(ctx.composeMediaTaskId);
                if (Objects.isNull(mediaTask)) {
                    continue;
                }
                if (MediaTaskStatus.FAILED.name().equals(mediaTask.getStatus())) {
                    ctx.status = TASK_STATUS_FAILED;
                    ctx.errorMessage = TaskErrorPresentation.toUserMessage(
                            mediaTask.getModelName(),
                            mediaTask.getErrorMessage(),
                            Messages.get("error.application_core.media.provider.impl.mps_video_provider_client.1"));
                    log.error(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.19",
                            taskId,
                            ctx.storyboardId,
                            ctx.composeMediaTaskId,
                            mediaTask.getErrorMessage()));
                } else if (MediaTaskStatus.SUCCEEDED.name().equals(mediaTask.getStatus())
                        && StrUtil.isNotBlank(mediaTask.getOssUrl())) {
                    finalizeDubbedItem(taskId, ctx, mediaTask, userId);
                }
            }
            writeResultData(taskId, TASK_STATUS_PROCESSING, items, null);
            long done = items.stream().filter(ItemContext::finished).count();
            int progress = PROGRESS_COMPOSE_BASE + (int) (done * PROGRESS_COMPOSE_SPAN / total);
            sseManager.sendProgress(taskId, SSE_STAGE, progress, String.format("配音视频合成中 %d/%d", done, total));
        }
        for (ItemContext ctx : items) {
            if (!ctx.finished()) {
                ctx.status = TASK_STATUS_FAILED;
                ctx.errorMessage = "合成超时";
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.20",
                        taskId,
                        ctx.storyboardId,
                        ctx.composeMediaTaskId));
            }
        }
    }

    private void finalizeDubbedItem(Long taskId, ItemContext ctx, RightHandMediaTask mediaTask, Long userId) {
        boolean hasProviderTaskId = StrUtil.isNotBlank(mediaTask.getProviderTaskId());
        RightHandGenRecord dubbedRecord = null;
        for (int i = 0; i < GEN_RECORD_WAIT_MAX_TIMES; i++) {
            if (stopAudioBatchIfCancelled(taskId)) {
                return;
            }
            dubbedRecord = rightHandGenRecordService
                    .list(Wrappers.<RightHandGenRecord>lambdaQuery()
                            .select(RightHandGenRecord::getId, RightHandGenRecord::getFileUrl)
                            .eq(RightHandGenRecord::getStoryboardId, ctx.storyboardId)
                            .eq(RightHandGenRecord::getGenType, ComposeConstants.GEN_TYPE_COMPOSE)
                            .eq(hasProviderTaskId, RightHandGenRecord::getTaskId, mediaTask.getProviderTaskId())
                            .eq(!hasProviderTaskId, RightHandGenRecord::getFileUrl, mediaTask.getOssUrl())
                            .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                            .orderByDesc(RightHandGenRecord::getId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (Objects.nonNull(dubbedRecord)) {
                break;
            }
            try {
                Thread.sleep(GEN_RECORD_WAIT_INTERVAL_MS);
            } catch (InterruptedException e) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (stopAudioBatchIfCancelled(taskId)) {
            return;
        }
        if (Objects.isNull(dubbedRecord)) {
            ctx.status = TASK_STATUS_FAILED;
            ctx.errorMessage = "成片入库超时";
            log.error(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.21",
                    taskId,
                    ctx.storyboardId,
                    ctx.composeMediaTaskId));
            return;
        }
        ctx.dubbedVideoRecordId = dubbedRecord.getId();
        ctx.dubbedVideoUrl = dubbedRecord.getFileUrl();
        RightHandGenRecord finalDubbedRecord = dubbedRecord;
        try {
            if (stopAudioBatchIfCancelled(taskId)) {
                return;
            }
            String executionTraceId = requireAudioSubmissionTrace(taskId);
            batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
                SetFinalSelectionRequest select = new SetFinalSelectionRequest();
                select.setStoryboardId(ctx.storyboardId);
                select.setRecordId(finalDubbedRecord.getId());
                select.setRecordType(RECORD_TYPE_VIDEO);
                storyboardWorkbenchService.setFinalSelection(select, userId);
                ctx.status = TASK_STATUS_SUCCEEDED;
                return null;
            });
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.22",
                    taskId,
                    ctx.storyboardId,
                    ctx.dubbedVideoRecordId,
                    ctx.originalVideoRecordId));
        } catch (Exception e) {
            ctx.status = TASK_STATUS_FAILED;
            ctx.errorMessage = "切换主视频失败";
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.23",
                            taskId,
                            ctx.storyboardId,
                            ctx.dubbedVideoRecordId),
                    e);
        }
    }

    private List<Map<String, Object>> toItemMaps(List<ItemContext> items) {
        List<Map<String, Object>> result = new ArrayList<>(items.size());
        for (ItemContext ctx : items) {
            Map<String, Object> item = new LinkedHashMap<>();
            item.put("storyboardId", ctx.storyboardId);
            item.put("speakerRoles", Objects.isNull(ctx.speakerRoles) ? new ArrayList<>() : ctx.speakerRoles);
            item.put("voiceLibraryId", ctx.voiceLibraryId);
            item.put("audioRecordId", ctx.audioRecordId);
            item.put("originalVideoRecordId", ctx.originalVideoRecordId);
            item.put("dubbedVideoRecordId", ctx.dubbedVideoRecordId);
            item.put("dubbedVideoUrl", ctx.dubbedVideoUrl);
            item.put("status", Objects.isNull(ctx.status) ? TASK_STATUS_PROCESSING : ctx.status);
            item.put("errorMessage", ctx.errorMessage);
            result.add(item);
        }
        return result;
    }

    private List<String> resolveSpeakerRoles(String dialogueText) {
        List<String> roles = new ArrayList<>();
        if (StrUtil.isBlank(dialogueText)) {
            return roles;
        }
        try {
            List<DialogueSegment> segments = audioReferenceResolver.parse(dialogueText);
            Set<String> seen = new LinkedHashSet<>();
            for (DialogueSegment segment : segments) {
                if (segment.isNarration() || StrUtil.isBlank(segment.getRoleName())) {
                    continue;
                }
                seen.add(segment.getRoleName().trim());
            }
            roles.addAll(seen);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.24",
                    ex.getMessage()));
        }
        return roles;
    }

    private void assertFallbackVoicePaired(Long voiceLibraryId, Long voiceModelId, String timbreCode) {
        if (Objects.nonNull(voiceLibraryId)) {
            return;
        }
        boolean hasModelId = Objects.nonNull(voiceModelId);
        boolean hasTimbre = StrUtil.isNotBlank(timbreCode);
        if (hasModelId != hasTimbre) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.25",
                    voiceModelId,
                    timbreCode));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.9"));
        }
    }

    private List<RightHandStoryboard> loadDialogueStoryboards(StoryboardAudioBatchRequest request, Long userId) {
        List<Long> ids = null;
        if (CollectionUtil.isNotEmpty(request.getStoryboardIds())) {
            ids = request.getStoryboardIds().stream()
                    .filter(Objects::nonNull)
                    .distinct()
                    .collect(Collectors.toList());
            if (CollectionUtil.isEmpty(ids)) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.26",
                        request.getProjectId(),
                        request.getEpisodeId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.asset.audio.service.impl.audio_asset_business_service_impl.1"));
            }
        }
        List<RightHandStoryboard> storyboards =
                rightHandStoryboardService.list(Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId,
                                RightHandStoryboard::getDialogueText,
                                RightHandStoryboard::getSortOrder,
                                RightHandStoryboard::getFinalVideoId,
                                RightHandStoryboard::getProjectId,
                                RightHandStoryboard::getEpisodeId)
                        .eq(RightHandStoryboard::getProjectId, request.getProjectId())
                        .eq(RightHandStoryboard::getEpisodeId, request.getEpisodeId())
                        .eq(RightHandStoryboard::getUserId, userId)
                        .eq(RightHandStoryboard::getDelFlag, DEL_FLAG_NORMAL)
                        .in(CollectionUtil.isNotEmpty(ids), RightHandStoryboard::getId, ids)
                        .orderByAsc(RightHandStoryboard::getSortOrder)
                        .orderByAsc(RightHandStoryboard::getId));
        if (CollectionUtil.isNotEmpty(ids) && storyboards.size() != ids.size()) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.27",
                    request.getProjectId(),
                    request.getEpisodeId(),
                    ids.size(),
                    storyboards.size()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.5"));
        }
        if (CollectionUtil.isEmpty(storyboards)) {
            return new ArrayList<>();
        }
        return storyboards.stream()
                .filter(s -> StrUtil.isNotBlank(DialogueTextSanitizer.sanitize(s.getDialogueText())))
                .collect(Collectors.toList());
    }

    private Set<Long> loadDubbedStoryboardIds(List<RightHandStoryboard> targets, Long userId) {
        Set<Long> storyboardIds =
                targets.stream().map(RightHandStoryboard::getId).collect(Collectors.toSet());
        List<RightHandGenRecord> dubbed = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(RightHandGenRecord::getStoryboardId)
                .in(RightHandGenRecord::getStoryboardId, storyboardIds)
                .eq(RightHandGenRecord::getUserId, userId)
                .eq(RightHandGenRecord::getGenType, ComposeConstants.GEN_TYPE_COMPOSE)
                .eq(RightHandGenRecord::getIsSelected, 1)
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL));
        return dubbed.stream()
                .map(RightHandGenRecord::getStoryboardId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
    }

    private Map<Long, RightHandGenRecord> loadAndValidateFinalVideos(List<RightHandStoryboard> targets, Long userId) {
        List<Long> missingVideo = targets.stream()
                .filter(s -> Objects.isNull(s.getFinalVideoId()))
                .map(RightHandStoryboard::getId)
                .collect(Collectors.toList());
        if (CollectionUtil.isNotEmpty(missingVideo)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.28",
                    missingVideo));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.10"));
        }
        Set<Long> videoRecordIds =
                targets.stream().map(RightHandStoryboard::getFinalVideoId).collect(Collectors.toSet());
        List<RightHandGenRecord> records = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(
                        RightHandGenRecord::getId, RightHandGenRecord::getUserId,
                        RightHandGenRecord::getFileUrl, RightHandGenRecord::getVideoDuration,
                        RightHandGenRecord::getGenType, RightHandGenRecord::getDelFlag)
                .in(RightHandGenRecord::getId, videoRecordIds));
        Map<Long, RightHandGenRecord> recordById =
                records.stream().collect(Collectors.toMap(RightHandGenRecord::getId, r -> r, (a, b) -> a));

        List<Long> composePointedIds = new ArrayList<>();
        for (RightHandStoryboard storyboard : targets) {
            RightHandGenRecord record = recordById.get(storyboard.getFinalVideoId());
            if (Objects.nonNull(record) && ComposeConstants.GEN_TYPE_COMPOSE.equals(record.getGenType())) {
                composePointedIds.add(storyboard.getId());
            }
        }
        Map<Long, RightHandGenRecord> fallbackOriginals = loadLatestOriginalVideos(composePointedIds, userId);

        Map<Long, RightHandGenRecord> result = new HashMap<>();
        for (RightHandStoryboard storyboard : targets) {
            RightHandGenRecord record = recordById.get(storyboard.getFinalVideoId());
            if (Objects.nonNull(record) && ComposeConstants.GEN_TYPE_COMPOSE.equals(record.getGenType())) {
                record = fallbackOriginals.get(storyboard.getId());
                if (Objects.isNull(record)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.29",
                            storyboard.getId()));
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.10"));
                }
            }
            if (Objects.isNull(record)
                    || !Objects.equals(DEL_FLAG_NORMAL, record.getDelFlag())
                    || !Objects.equals(userId, record.getUserId())
                    || StrUtil.isBlank(record.getFileUrl())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.30",
                        storyboard.getId(),
                        storyboard.getFinalVideoId()));
                throw new ServiceException(Messages.get(
                        "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.11"));
            }
            if (Objects.isNull(record.getVideoDuration()) || record.getVideoDuration() <= 0) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.31",
                        storyboard.getId(),
                        record.getId()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.8"));
            }
            result.put(storyboard.getId(), record);
        }
        return result;
    }

    private Map<Long, RightHandGenRecord> loadLatestOriginalVideos(List<Long> storyboardIds, Long userId) {
        Map<Long, RightHandGenRecord> result = new HashMap<>();
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return result;
        }
        List<RightHandGenRecord> records = rightHandGenRecordService.list(Wrappers.<RightHandGenRecord>lambdaQuery()
                .select(
                        RightHandGenRecord::getId,
                        RightHandGenRecord::getStoryboardId,
                        RightHandGenRecord::getUserId,
                        RightHandGenRecord::getFileUrl,
                        RightHandGenRecord::getVideoDuration,
                        RightHandGenRecord::getGenType,
                        RightHandGenRecord::getDelFlag)
                .in(RightHandGenRecord::getStoryboardId, storyboardIds)
                .eq(RightHandGenRecord::getUserId, userId)
                .in(
                        RightHandGenRecord::getGenType,
                        GenTypeEnum.I2V.getValue(),
                        GenTypeEnum.MULTI.getValue(),
                        GenTypeEnum.EDGE.getValue(),
                        GenTypeEnum.UPLOAD_VIDEO.getValue())
                .eq(RightHandGenRecord::getDelFlag, DEL_FLAG_NORMAL)
                .isNotNull(RightHandGenRecord::getFileUrl)
                .orderByAsc(RightHandGenRecord::getId));
        for (RightHandGenRecord record : records) {
            if (StrUtil.isNotBlank(record.getFileUrl())) {
                result.put(record.getStoryboardId(), record);
            }
        }
        return result;
    }

    private Map<Long, Map<Integer, Long>> resolveSegmentVoiceBindings(
            List<RightHandStoryboard> targets, Long projectId, Long episodeId, Long userId) {
        Map<Long, Map<Integer, Long>> result = new HashMap<>();
        List<RightHandRolePropScene> assets = rpsService.list(Wrappers.<RightHandRolePropScene>lambdaQuery()
                .select(RightHandRolePropScene::getId, RightHandRolePropScene::getName)
                .eq(RightHandRolePropScene::getProjectId, projectId)
                .eq(RightHandRolePropScene::getUserId, userId)
                .eq(RightHandRolePropScene::getAssetType, ASSET_TYPE_CHARACTER)
                .eq(RightHandRolePropScene::getDelFlag, DEL_FLAG_NORMAL));
        if (CollectionUtil.isEmpty(assets)) {
            return result;
        }
        Map<String, Long> assetIdByKey = new HashMap<>();
        for (RightHandRolePropScene asset : assets) {
            if (StrUtil.isNotBlank(asset.getName())) {
                assetIdByKey.putIfAbsent(
                        StoryboardImageReferenceResolver.normalizeAssetRefName(asset.getName()), asset.getId());
            }
        }
        Set<Long> assetIds = new LinkedHashSet<>(assetIdByKey.values());
        List<RightHandRoleVoiceBinding> bindings =
                roleVoiceBindingService.list(Wrappers.<RightHandRoleVoiceBinding>lambdaQuery()
                        .select(
                                RightHandRoleVoiceBinding::getAssetId,
                                RightHandRoleVoiceBinding::getEpisodeId,
                                RightHandRoleVoiceBinding::getVoiceLibraryId)
                        .in(RightHandRoleVoiceBinding::getAssetId, assetIds)
                        .eq(RightHandRoleVoiceBinding::getUserId, userId)
                        .and(wrapper -> wrapper.eq(RightHandRoleVoiceBinding::getEpisodeId, episodeId)
                                .or()
                                .eq(RightHandRoleVoiceBinding::getEpisodeId, 0L)
                                .or()
                                .isNull(RightHandRoleVoiceBinding::getEpisodeId))
                        .eq(RightHandRoleVoiceBinding::getStatus, STATUS_NORMAL)
                        .eq(RightHandRoleVoiceBinding::getDelFlag, DEL_FLAG_NORMAL));
        Map<Long, Long> voiceByAssetId = new HashMap<>();
        Map<Long, Boolean> exactByAssetId = new HashMap<>();
        for (RightHandRoleVoiceBinding binding : bindings) {
            if (Objects.isNull(binding.getAssetId()) || Objects.isNull(binding.getVoiceLibraryId())) {
                continue;
            }
            boolean exact = Objects.equals(binding.getEpisodeId(), episodeId);
            if (!voiceByAssetId.containsKey(binding.getAssetId())
                    || (exact && !Boolean.TRUE.equals(exactByAssetId.get(binding.getAssetId())))) {
                voiceByAssetId.put(binding.getAssetId(), binding.getVoiceLibraryId());
                exactByAssetId.put(binding.getAssetId(), exact);
            }
        }
        for (RightHandStoryboard storyboard : targets) {
            List<DialogueSegment> segments = audioReferenceResolver.parse(storyboard.getDialogueText());
            Map<Integer, Long> voiceBySegment = new LinkedHashMap<>();
            for (DialogueSegment segment : segments) {
                if (segment.isNarration()) {
                    continue;
                }
                Long assetId = lookupAssetId(assetIdByKey, segment);
                if (Objects.nonNull(assetId) && voiceByAssetId.containsKey(assetId)) {
                    voiceBySegment.put(segment.getIndex(), voiceByAssetId.get(assetId));
                }
            }
            if (CollectionUtil.isNotEmpty(voiceBySegment)) {
                result.put(storyboard.getId(), voiceBySegment);
            }
        }
        return result;
    }

    private Map<Long, Long> firstVoiceByStoryboard(Map<Long, Map<Integer, Long>> voiceByStoryboardSegment) {
        Map<Long, Long> result = new HashMap<>();
        for (Map.Entry<Long, Map<Integer, Long>> entry : voiceByStoryboardSegment.entrySet()) {
            entry.getValue().values().stream().findFirst().ifPresent(voiceId -> result.put(entry.getKey(), voiceId));
        }
        return result;
    }

    private Map<Long, Long> allVoiceBindings(Map<Long, Map<Integer, Long>> voiceByStoryboardSegment) {
        Map<Long, Long> result = new LinkedHashMap<>();
        long index = 0L;
        for (Map<Integer, Long> voiceBySegment : voiceByStoryboardSegment.values()) {
            for (Long voiceId : voiceBySegment.values()) {
                result.put(++index, voiceId);
            }
        }
        return result;
    }

    private List<Long> findUnresolvedStoryboards(
            List<RightHandStoryboard> targets, Map<Long, Map<Integer, Long>> bindings) {
        List<Long> result = new ArrayList<>();
        for (RightHandStoryboard storyboard : targets) {
            Map<Integer, Long> voiceBySegment = bindings.get(storyboard.getId());
            List<DialogueSegment> segments = audioReferenceResolver.parse(storyboard.getDialogueText());
            boolean unresolved = segments.stream()
                    .anyMatch(segment ->
                            Objects.isNull(voiceBySegment) || Objects.isNull(voiceBySegment.get(segment.getIndex())));
            if (unresolved) {
                result.add(storyboard.getId());
            }
        }
        return result;
    }

    private Long lookupAssetId(Map<String, Long> assetIdByKey, DialogueSegment segment) {
        Long hit = null;
        if (StrUtil.isNotBlank(segment.getRoleName())) {
            hit = assetIdByKey.get(StoryboardImageReferenceResolver.normalizeAssetRefName(segment.getRoleName()));
        }
        if (Objects.isNull(hit) && StrUtil.isNotBlank(segment.getRoleRef())) {
            hit = assetIdByKey.get(StoryboardImageReferenceResolver.normalizeAssetRefName(segment.getRoleRef()));
        }
        return hit;
    }

    private String validateVoicesUsable(Map<Long, Long> voiceByStoryboardId, Long fallbackVoiceLibraryId) {
        Set<Long> voiceIds = new LinkedHashSet<>(voiceByStoryboardId.values());
        if (Objects.nonNull(fallbackVoiceLibraryId)) {
            voiceIds.add(fallbackVoiceLibraryId);
        }
        voiceIds.remove(null);
        if (CollectionUtil.isEmpty(voiceIds)) {
            return null;
        }
        List<RightHandAiVoiceLibrary> voices =
                rightHandAiVoiceLibraryService.list(Wrappers.<RightHandAiVoiceLibrary>lambdaQuery()
                        .select(
                                RightHandAiVoiceLibrary::getId,
                                RightHandAiVoiceLibrary::getStatus,
                                RightHandAiVoiceLibrary::getDelFlag,
                                RightHandAiVoiceLibrary::getOfflineTime,
                                RightHandAiVoiceLibrary::getModelId)
                        .in(RightHandAiVoiceLibrary::getId, voiceIds));
        Map<Long, RightHandAiVoiceLibrary> voiceById =
                voices.stream().collect(Collectors.toMap(RightHandAiVoiceLibrary::getId, v -> v, (a, b) -> a));
        Set<Long> modelIds = new LinkedHashSet<>();
        long now = System.currentTimeMillis();
        for (Long voiceId : voiceIds) {
            RightHandAiVoiceLibrary voice = voiceById.get(voiceId);
            if (Objects.isNull(voice)
                    || !Objects.equals(DEL_FLAG_NORMAL, voice.getDelFlag())
                    || !Objects.equals(STATUS_NORMAL, voice.getStatus())) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.32",
                        voiceId));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.3"));
            }
            if (Objects.nonNull(voice.getOfflineTime())
                    && voice.getOfflineTime().getTime() <= now) {
                log.info(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.33",
                        voiceId,
                        voice.getOfflineTime()));
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.27"));
            }
            if (Objects.nonNull(voice.getModelId())) {
                modelIds.add(voice.getModelId());
            }
        }
        String representativeModelCode = null;
        if (CollectionUtil.isNotEmpty(modelIds)) {
            List<RightHandAiModel> models = rightHandAiModelService.list(Wrappers.<RightHandAiModel>lambdaQuery()
                    .select(
                            RightHandAiModel::getId,
                            RightHandAiModel::getStatus,
                            RightHandAiModel::getDelFlag,
                            RightHandAiModel::getModelType,
                            RightHandAiModel::getModelCode)
                    .in(RightHandAiModel::getId, modelIds));
            Map<Long, RightHandAiModel> modelById = models.stream()
                    .filter(m -> Objects.equals(STATUS_NORMAL, m.getStatus())
                            && Objects.equals(DEL_FLAG_NORMAL, m.getDelFlag()))
                    .collect(Collectors.toMap(RightHandAiModel::getId, m -> m, (a, b) -> a));
            for (Long modelId : modelIds) {
                RightHandAiModel model = modelById.get(modelId);
                if (Objects.isNull(model)) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.34",
                            modelId));
                    throw new ServiceException(Messages.get(
                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.12"));
                }
                if (!"audio".equalsIgnoreCase(model.getModelType())) {
                    log.info(Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.35",
                            modelId,
                            model.getModelType()));
                    throw new ServiceException(
                            Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.23"));
                }
                if (StrUtil.isBlank(representativeModelCode)) {
                    representativeModelCode = model.getModelCode();
                }
            }
        }
        return representativeModelCode;
    }

    private Long resolveStoryboardModelId(
            Long storyboardId,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, Long> modelIdByVoiceId,
            StoryboardAudioBatchRequest request) {
        Long voiceId = voiceByStoryboardId.get(storyboardId);
        if (Objects.isNull(voiceId)) {
            voiceId = request.getVoiceLibraryId();
        }
        if (Objects.nonNull(voiceId)) {
            return modelIdByVoiceId.get(voiceId);
        }
        return request.getVoiceModelId();
    }

    private String resolveFallbackModelCode(Long voiceModelId) {
        if (Objects.isNull(voiceModelId)) {
            return null;
        }
        RightHandAiModel model = rightHandAiModelService
                .list(Wrappers.<RightHandAiModel>lambdaQuery()
                        .select(
                                RightHandAiModel::getId,
                                RightHandAiModel::getStatus,
                                RightHandAiModel::getDelFlag,
                                RightHandAiModel::getModelType,
                                RightHandAiModel::getModelCode)
                        .eq(RightHandAiModel::getId, voiceModelId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (Objects.isNull(model)
                || !Objects.equals(STATUS_NORMAL, model.getStatus())
                || !Objects.equals(DEL_FLAG_NORMAL, model.getDelFlag())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.36",
                    voiceModelId));
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.12"));
        }
        if (!"audio".equalsIgnoreCase(model.getModelType())) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.37",
                    voiceModelId,
                    model.getModelType()));
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.23"));
        }
        return model.getModelCode();
    }

    private RightHandExtractTask findActiveTask(Long projectId, Long episodeId, Long userId) {
        return extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId, RightHandExtractTask::getStatus)
                        .eq(RightHandExtractTask::getProjectId, projectId)
                        .eq(RightHandExtractTask::getEpisodeId, episodeId)
                        .eq(RightHandExtractTask::getUserId, userId)
                        .eq(RightHandExtractTask::getTaskType, TASK_TYPE_AUDIO_BATCH)
                        .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                        .eq(RightHandExtractTask::getDelFlag, DEL_FLAG_NORMAL)
                        .orderByDesc(RightHandExtractTask::getId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
    }

    private void failTask(Long taskId, String errorMessage) {
        boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                .eq(RightHandExtractTask::getId, taskId)
                .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                .set(RightHandExtractTask::getStatus, TASK_STATUS_FAILED)
                .set(RightHandExtractTask::getErrorMessage, errorMessage)
                .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage))
                .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate()));
        if (updated) {
            batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
        }
    }

    private boolean stopAudioBatchIfCancelled(Long taskId) {
        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (!assetExtractService.isTaskCancelled(taskId)) {
            return current == null || !isActiveAudioParent(current);
        }
        return batchParentSubmissionGuard.execute(taskId, () -> {
            RightHandExtractTask lockedTask = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (lockedTask == null || TASK_STATUS_CANCELLED.equals(lockedTask.getStatus())) {
                return true;
            }
            if (!assetExtractService.isTaskCancelled(taskId)) {
                return !isActiveAudioParent(lockedTask);
            }
            boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                    .eq(RightHandExtractTask::getId, taskId)
                    .in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING)
                    .set(RightHandExtractTask::getStatus, TASK_STATUS_CANCELLED)
                    .set(RightHandExtractTask::getErrorMessage, "用户取消")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(
                                    Messages.get(
                                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")))
                    .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate()));
            RightHandExtractTask cancelledTask = extractTaskService.selectRightHandExtractTaskById(taskId);
            if (cancelledTask != null && TASK_STATUS_CANCELLED.equals(cancelledTask.getStatus())) {
                batchTaskSlotService.releaseForTask(cancelledTask);
                if (updated) {
                    sseManager.sendCancelled(
                            taskId,
                            Messages.get(
                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                }
                return true;
            }
            return !isActiveAudioParent(cancelledTask);
        });
    }

    private void requireAudioSubmissionActive(Long taskId) {
        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (assetExtractService.isTaskCancelled(taskId) || !isActiveAudioParent(current)) {
            throw new ServiceException(Messages.get(
                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
        }
    }

    private String requireAudioSubmissionTrace(Long taskId) {
        RightHandExtractTask parent = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(parent) || StrUtil.isBlank(parent.getBillingTraceId())) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.25"));
        }
        return parent.getBillingTraceId();
    }

    private boolean isActiveAudioParent(RightHandExtractTask task) {
        return task != null
                && TASK_TYPE_AUDIO_BATCH.equals(task.getTaskType())
                && (TASK_STATUS_PENDING.equals(task.getStatus()) || TASK_STATUS_PROCESSING.equals(task.getStatus()));
    }

    private String buildInputSnapshot(
            StoryboardAudioBatchRequest request,
            List<RightHandStoryboard> targets,
            Map<Long, Long> voiceByStoryboardId,
            Map<Long, RightHandGenRecord> finalVideoByStoryboardId,
            BatchTaskSlotReservation slotReservation) {
        Map<String, Object> snapshot = new LinkedHashMap<>();
        snapshot.put("projectId", request.getProjectId());
        snapshot.put("episodeId", request.getEpisodeId());
        snapshot.put(
                "storyboardIds",
                targets.stream().map(RightHandStoryboard::getId).collect(Collectors.toList()));
        snapshot.put("fallbackVoiceLibraryId", request.getVoiceLibraryId());
        snapshot.put("overwrite", Boolean.TRUE.equals(request.getOverwrite()));
        snapshot.put("resolvedVoices", voiceByStoryboardId);
        Map<Long, Long> originalVideoIds = new LinkedHashMap<>();
        for (RightHandStoryboard s : targets) {
            RightHandGenRecord record = finalVideoByStoryboardId.get(s.getId());
            originalVideoIds.put(s.getId(), Objects.isNull(record) ? null : record.getId());
        }
        snapshot.put("originalVideoRecordIds", originalVideoIds);
        batchTaskSlotService.attachSnapshotMetadata(snapshot, slotReservation);
        try {
            return OBJECT_MAPPER.writeValueAsString(snapshot);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.38"),
                    e);
            throw new ServiceException(
                    Messages.get("error.application_core.rps.service.impl.asset_extract_service_impl.41"));
        }
    }

    private void writeResultData(Long taskId, String status, List<ItemContext> items, String errorMessage) {
        String json;
        try {
            Map<String, Object> data = new LinkedHashMap<>();
            data.put("items", toItemMaps(items));
            json = OBJECT_MAPPER.writeValueAsString(data);
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.39",
                            taskId),
                    e);
            return;
        }
        String executionTraceId = requireAudioSubmissionTrace(taskId);
        batchParentSubmissionGuard.executeManagedBusinessCommit(taskId, executionTraceId, () -> {
            LambdaUpdateWrapper<RightHandExtractTask> update = Wrappers.lambdaUpdate();
            update.eq(RightHandExtractTask::getId, taskId);
            update.in(RightHandExtractTask::getStatus, TASK_STATUS_PENDING, TASK_STATUS_PROCESSING);
            update.set(RightHandExtractTask::getResultData, json);
            if (!TASK_STATUS_PROCESSING.equals(status)) {
                update.set(RightHandExtractTask::getStatus, status);
                update.set(RightHandExtractTask::getErrorMessage, errorMessage)
                        .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
            }
            update.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            boolean updated = extractTaskService.update(update);
            if (updated && !TASK_STATUS_PROCESSING.equals(status)) {
                batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(taskId));
            }
            return null;
        });
    }
}
