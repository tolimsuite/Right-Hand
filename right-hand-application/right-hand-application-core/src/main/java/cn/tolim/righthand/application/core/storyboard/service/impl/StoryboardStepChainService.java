package cn.tolim.righthand.application.core.storyboard.service.impl;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.RightHandStoryboard;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandStoryboardService;
import cn.tolim.righthand.application.core.rps.queue.BatchParentSubmissionGuard;
import cn.tolim.righthand.application.core.rps.queue.BatchPromptTerminalEvent;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotReservation;
import cn.tolim.righthand.application.core.rps.queue.BatchTaskSlotService;
import cn.tolim.righthand.application.core.rps.queue.TaskCancelFlagManager;
import cn.tolim.righthand.application.core.storyboard.dto.ChainTriggerResult;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardImageGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoFromImageGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGenerateVO;
import cn.tolim.righthand.application.core.storyboard.dto.StoryboardVideoGridGenerateRequest;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import java.util.function.Function;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class StoryboardStepChainService {
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String STATUS_SUCCEEDED = "SUCCEEDED";
    private static final String STATUS_PARTIAL_FAILED = "PARTIAL_FAILED";
    private static final String TASK_TYPE_IMAGE_PROMPT = "storyboard_image_prompt_batch";
    private static final String TASK_TYPE_VIDEO_PROMPT = "storyboard_video_prompt_batch";
    private static final String CHAIN_TYPE_IMAGE = "image";
    private static final String CHAIN_TYPE_VIDEO = "video";
    private static final String CHAIN_TYPE_VIDEO_IMAGE = "video_image";
    private static final String CHAIN_TYPE_VIDEO_GRID = "video_grid";

    private static final String CHILD_TASK_TYPE_IMAGE = "storyboard_image_generate";
    private static final String CHILD_TASK_TYPE_VIDEO = "storyboard_video_generate";

    private static final String REDIS_CHAIN_SHOTS_PREFIX = "sb:chain:shots:";
    private static final long CHAIN_ONCE_TTL_SECONDS = 24L * 3600L;
    private static final String REDIS_CHAIN_CHILD_IMAGE_PREFIX = "sb:chain:childImage:";
    private static final int CHAIN_CHILD_BATCH_SIZE = 20;
    private static final String CHAIN_IMAGE_FAILED_MESSAGE = "出图提交失败";
    private static final String CHAIN_VIDEO_FAILED_MESSAGE = "视频提交失败";

    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private IRightHandStoryboardService rightHandStoryboardService;

    @Resource
    private IStoryboardImageGenerationService storyboardImageGenerationService;

    @Resource
    private IStoryboardVideoGenerationService storyboardVideoGenerationService;

    @Resource
    private RedisCache redisCache;

    @Resource
    private BatchTaskSlotService batchTaskSlotService;

    @Resource
    private BatchParentSubmissionGuard batchParentSubmissionGuard;

    @Resource
    private TaskCancelFlagManager taskCancelFlagManager;

    @EventListener
    public void onBatchPromptTerminalEvent(BatchPromptTerminalEvent event) {
        if (event == null) {
            return;
        }
        ChainTriggerResult result = onPromptBatchTerminal(event.getTaskId(), event.getTaskType(), event.getStatus());
        event.setChainChildTaskId(result.getChildTaskId());
        event.setChainChildTaskIds(result.getChildTaskIds());
        event.setChainChildTaskType(result.getChildTaskType());
        event.setChainRequested(result.isChainRequested());
        event.setChainFailed(result.isChainFailed());
        event.setChainMessage(result.getMessage());
    }

    public ChainTriggerResult onPromptBatchTerminal(Long taskId, String taskType, String status) {
        if (Objects.isNull(taskId) || taskType == null) {
            return ChainTriggerResult.empty();
        }
        if (!TASK_TYPE_IMAGE_PROMPT.equals(taskType) && !TASK_TYPE_VIDEO_PROMPT.equals(taskType)) {
            return ChainTriggerResult.empty();
        }
        if (!STATUS_SUCCEEDED.equals(status) && !STATUS_PARTIAL_FAILED.equals(status)) {
            return ChainTriggerResult.empty();
        }

        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getInputSnapshot())) {
            return ChainTriggerResult.empty();
        }
        if (isChainCancelled(task.getResultData())) {
            return ChainTriggerResult.empty();
        }
        if (taskCancelFlagManager.isCancelled(taskId)) {
            return ChainTriggerResult.empty();
        }

        Map<String, Object> chainNext;
        List<Long> storyboardIds;
        try {
            JsonNode root = OBJECT_MAPPER.readTree(task.getInputSnapshot());
            JsonNode chainNode = root.path("chainNext");
            if (chainNode.isMissingNode() || chainNode.isNull()) {
                return ChainTriggerResult.empty();
            }
            chainNext = OBJECT_MAPPER.convertValue(chainNode, Map.class);
            storyboardIds = new ArrayList<>();
            JsonNode arr = root.path("storyboardIds");
            if (arr.isArray()) {
                for (JsonNode n : arr) {
                    if (n.canConvertToLong()) {
                        storyboardIds.add(n.asLong());
                    }
                }
            }
        } catch (Exception e) {
            log.warn(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_step_chain_service.1", taskId),
                    e);
            return ChainTriggerResult.failed(
                    chainChildTypeByTaskType(taskType), chainFailureMessageByTaskType(taskType));
        }
        if (CollectionUtil.isEmpty(storyboardIds) || CollectionUtil.isEmpty(chainNext)) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.2",
                    taskId,
                    storyboardIds,
                    chainNext));
            return ChainTriggerResult.failed(
                    chainChildTypeByTaskType(taskType), chainFailureMessageByTaskType(taskType));
        }

        Long userId = task.getUserId();
        String type = strVal(chainNext.get("type"));
        try {
            BatchTaskSlotReservation slotReservation = batchTaskSlotService.reservationFromTask(task);
            if (slotReservation == null) {
                throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.2"));
            }
            PersistedChainChildren persistedChildren = loadPersistedChainChildren(task, slotReservation, type);
            backfillClaimedShots(taskId, persistedChildren.storyboardIds());
            List<Long> readyShots = filterReadyShots(type, storyboardIds);
            if (isSupportedChainType(type) && CollectionUtil.isEmpty(readyShots)) {
                return ChainTriggerResult.empty();
            }
            if (persistedChildren.storyboardIds().containsAll(readyShots)) {
                List<Long> existingChildIds = parseExistingChainChildTaskIds(task.getResultData());
                for (Long childTaskId : persistedChildren.childTaskIds()) {
                    if (!existingChildIds.contains(childTaskId)) {
                        existingChildIds.add(childTaskId);
                    }
                }
                return CollectionUtil.isEmpty(existingChildIds)
                        ? ChainTriggerResult.empty()
                        : ChainTriggerResult.success(existingChildIds, chainChildType(type));
            }
            batchTaskSlotService.requireOwned(slotReservation);
            String handoffToken = batchTaskSlotService.openHandoff(slotReservation);
            if (StrUtil.isBlank(handoffToken)) {
                return ChainTriggerResult.empty();
            }
            releaseShots(
                    taskId,
                    readyShots.stream()
                            .filter(storyboardId ->
                                    !persistedChildren.storyboardIds().contains(storyboardId))
                            .toList());
            List<Long> childIds = new ArrayList<>();
            try {
                if (CHAIN_TYPE_IMAGE.equals(type)) {
                    triggerImage(taskId, storyboardIds, userId, chainNext, slotReservation, handoffToken, childIds);
                    return CollectionUtil.isEmpty(childIds)
                            ? ChainTriggerResult.empty()
                            : ChainTriggerResult.success(childIds, CHILD_TASK_TYPE_IMAGE);
                } else if (CHAIN_TYPE_VIDEO_IMAGE.equals(type)) {
                    triggerVideoFromImage(
                            taskId, storyboardIds, userId, chainNext, slotReservation, handoffToken, childIds);
                    return CollectionUtil.isEmpty(childIds)
                            ? ChainTriggerResult.empty()
                            : ChainTriggerResult.success(childIds, CHILD_TASK_TYPE_VIDEO);
                } else if (CHAIN_TYPE_VIDEO_GRID.equals(type)) {
                    triggerVideoGrid(taskId, storyboardIds, userId, chainNext, slotReservation, handoffToken, childIds);
                    return CollectionUtil.isEmpty(childIds)
                            ? ChainTriggerResult.empty()
                            : ChainTriggerResult.success(childIds, CHILD_TASK_TYPE_VIDEO);
                } else if (CHAIN_TYPE_VIDEO.equals(type)) {
                    triggerVideo(taskId, storyboardIds, userId, chainNext, slotReservation, handoffToken, childIds);
                    return CollectionUtil.isEmpty(childIds)
                            ? ChainTriggerResult.empty()
                            : ChainTriggerResult.success(childIds, CHILD_TASK_TYPE_VIDEO);
                }
            } finally {
                if (batchTaskSlotService.closeHandoff(slotReservation, handoffToken)) {
                    releaseAfterHandoff(taskId, childIds);
                }
            }
        } catch (ChainSubmitException e) {
            if (taskCancelFlagManager.isCancelled(taskId)) {
                return ChainTriggerResult.empty();
            }
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_step_chain_service.3",
                            taskId,
                            type,
                            e.getChildTaskIds()),
                    e);
            return ChainTriggerResult.failed(
                    e.getChildTaskType(), e.getChildTaskIds(), resolveChainFailureMessage(type, e));
        } catch (Exception e) {
            if (taskCancelFlagManager.isCancelled(taskId)) {
                return ChainTriggerResult.empty();
            }
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_step_chain_service.4",
                            taskId,
                            type),
                    e);
            return ChainTriggerResult.failed(chainChildType(type), resolveChainFailureMessage(type, e));
        }
        log.warn(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_step_chain_service.5", taskId, type));
        return ChainTriggerResult.failed(chainChildType(type), chainFailureMessage(type));
    }

    private String chainChildType(String type) {
        return CHAIN_TYPE_IMAGE.equals(type) ? CHILD_TASK_TYPE_IMAGE : CHILD_TASK_TYPE_VIDEO;
    }

    private String chainChildTypeByTaskType(String taskType) {
        return TASK_TYPE_IMAGE_PROMPT.equals(taskType) ? CHILD_TASK_TYPE_IMAGE : CHILD_TASK_TYPE_VIDEO;
    }

    private String chainFailureMessage(String type) {
        return CHAIN_TYPE_IMAGE.equals(type) ? CHAIN_IMAGE_FAILED_MESSAGE : CHAIN_VIDEO_FAILED_MESSAGE;
    }

    private String chainFailureMessageByTaskType(String taskType) {
        return TASK_TYPE_IMAGE_PROMPT.equals(taskType) ? CHAIN_IMAGE_FAILED_MESSAGE : CHAIN_VIDEO_FAILED_MESSAGE;
    }

    String resolveChainFailureMessage(String type, Throwable throwable) {
        Throwable current = throwable;
        int depth = 0;
        while (Objects.nonNull(current) && depth < 10) {
            if (current instanceof ServiceException serviceException
                    && StrUtil.isNotBlank(serviceException.getMessage())) {
                return StrUtil.sub(serviceException.getMessage(), 0, 12);
            }
            current = current.getCause();
            depth++;
        }
        String fallback = chainFailureMessage(type);
        String rawMessage = Objects.isNull(throwable) ? null : throwable.getMessage();
        return StrUtil.sub(TaskErrorPresentation.toUserMessage(rawMessage, fallback), 0, 12);
    }

    private void triggerImage(
            Long promptTaskId,
            List<Long> storyboardIds,
            Long userId,
            Map<String, Object> chainNext,
            BatchTaskSlotReservation slotReservation,
            String handoffToken,
            List<Long> childTaskIds) {
        List<Long> ready = filterByPrompt(storyboardIds, RightHandStoryboard::getImagePrompt);
        List<Long> toTrigger = claimUntriggeredShots(promptTaskId, ready);
        if (CollectionUtil.isEmpty(toTrigger)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.6",
                    promptTaskId,
                    userId));
            return;
        }
        List<Long> submittedShots = new ArrayList<>();
        try {
            for (List<Long> batchIds : splitBatches(toTrigger)) {
                StoryboardImageGenerateRequest req = new StoryboardImageGenerateRequest();
                req.setStoryboardIds(batchIds);
                req.setAgentCode(strVal(chainNext.get("agentCode")));
                req.setModelName(strVal(chainNext.get("modelName")));
                req.setAspectRatio(strVal(chainNext.get("aspectRatio")));
                req.setSize(strVal(chainNext.get("size")));
                req.setNegativePrompt(strVal(chainNext.get("negativePrompt")));
                StoryboardImageGenerateVO vo = executeRootChainSubmission(
                        promptTaskId,
                        slotReservation,
                        handoffToken,
                        () -> storyboardImageGenerationService.generateImage(req, userId, true, slotReservation));
                Long childTaskId = Objects.isNull(vo) ? null : vo.getTaskId();
                ensureChildTaskCreated(promptTaskId, batchIds, childTaskId);
                childTaskIds.add(childTaskId);
                submittedShots.addAll(batchIds);
                recordChildImageTask(promptTaskId, vo);
            }
        } catch (RuntimeException e) {
            releaseShots(promptTaskId, remainingShots(toTrigger, submittedShots));
            throw new ChainSubmitException(CHILD_TASK_TYPE_IMAGE, childTaskIds, e);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_step_chain_service.7",
                promptTaskId,
                toTrigger.size(),
                childTaskIds,
                userId));
    }

    private void triggerVideo(
            Long promptTaskId,
            List<Long> storyboardIds,
            Long userId,
            Map<String, Object> chainNext,
            BatchTaskSlotReservation slotReservation,
            String handoffToken,
            List<Long> childTaskIds) {
        List<Long> ready = filterByPrompt(storyboardIds, RightHandStoryboard::getVideoPrompt);
        List<Long> toTrigger = claimUntriggeredShots(promptTaskId, ready);
        if (CollectionUtil.isEmpty(toTrigger)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.8",
                    promptTaskId,
                    userId));
            return;
        }
        List<Long> submittedShots = new ArrayList<>();
        try {
            for (List<Long> batchIds : splitBatches(toTrigger)) {
                StoryboardVideoGenerateRequest req = new StoryboardVideoGenerateRequest();
                req.setStoryboardIds(batchIds);
                req.setModelName(strVal(chainNext.get("modelName")));
                req.setAspectRatio(strVal(chainNext.get("aspectRatio")));
                req.setResolution(strVal(chainNext.get("resolution")));
                if (chainNext.get("durationSeconds") instanceof Number n) {
                    req.setDurationSeconds(n.intValue());
                }
                if (chainNext.get("generateAudio") instanceof Boolean b) {
                    req.setGenerateAudio(b);
                }
                StoryboardVideoGenerateVO vo = executeRootChainSubmission(
                        promptTaskId,
                        slotReservation,
                        handoffToken,
                        () -> storyboardVideoGenerationService.generateVideo(req, userId, true, slotReservation));
                Long childTaskId = Objects.isNull(vo) ? null : vo.getTaskId();
                ensureChildTaskCreated(promptTaskId, batchIds, childTaskId);
                childTaskIds.add(childTaskId);
                submittedShots.addAll(batchIds);
            }
        } catch (RuntimeException e) {
            releaseShots(promptTaskId, remainingShots(toTrigger, submittedShots));
            throw new ChainSubmitException(CHILD_TASK_TYPE_VIDEO, childTaskIds, e);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_step_chain_service.9",
                promptTaskId,
                toTrigger.size(),
                childTaskIds,
                userId));
    }

    private void triggerVideoFromImage(
            Long promptTaskId,
            List<Long> storyboardIds,
            Long userId,
            Map<String, Object> chainNext,
            BatchTaskSlotReservation slotReservation,
            String handoffToken,
            List<Long> childTaskIds) {
        List<Long> ready = filterByPrompt(storyboardIds, RightHandStoryboard::getVideoPromptImage);
        List<Long> toTrigger = claimUntriggeredShots(promptTaskId, ready);
        if (CollectionUtil.isEmpty(toTrigger)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.10",
                    promptTaskId,
                    userId));
            return;
        }
        List<Long> submittedShots = new ArrayList<>();
        try {
            for (List<Long> batchIds : splitBatches(toTrigger)) {
                StoryboardVideoFromImageGenerateRequest req = new StoryboardVideoFromImageGenerateRequest();
                req.setStoryboardIds(batchIds);
                req.setModelName(strVal(chainNext.get("modelName")));
                req.setAspectRatio(strVal(chainNext.get("aspectRatio")));
                req.setResolution(strVal(chainNext.get("resolution")));
                if (chainNext.get("durationSeconds") instanceof Number n) {
                    req.setDurationSeconds(n.intValue());
                }
                if (chainNext.get("generateAudio") instanceof Boolean b) {
                    req.setGenerateAudio(b);
                }
                StoryboardVideoGenerateVO vo = executeRootChainSubmission(
                        promptTaskId,
                        slotReservation,
                        handoffToken,
                        () -> storyboardVideoGenerationService.generateVideoFromImage(
                                req, userId, true, slotReservation));
                Long childTaskId = Objects.isNull(vo) ? null : vo.getTaskId();
                ensureChildTaskCreated(promptTaskId, batchIds, childTaskId);
                childTaskIds.add(childTaskId);
                submittedShots.addAll(batchIds);
            }
        } catch (RuntimeException e) {
            releaseShots(promptTaskId, remainingShots(toTrigger, submittedShots));
            throw new ChainSubmitException(CHILD_TASK_TYPE_VIDEO, childTaskIds, e);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_step_chain_service.11",
                promptTaskId,
                toTrigger.size(),
                childTaskIds,
                userId));
    }

    private void triggerVideoGrid(
            Long promptTaskId,
            List<Long> storyboardIds,
            Long userId,
            Map<String, Object> chainNext,
            BatchTaskSlotReservation slotReservation,
            String handoffToken,
            List<Long> childTaskIds) {
        List<Long> ready = filterByPrompt(storyboardIds, RightHandStoryboard::getVideoPromptImage);
        List<Long> toTrigger = claimUntriggeredShots(promptTaskId, ready);
        if (CollectionUtil.isEmpty(toTrigger)) {
            log.info(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.12",
                    promptTaskId,
                    userId));
            return;
        }
        List<Long> submittedShots = new ArrayList<>();
        try {
            for (List<Long> batchIds : splitBatches(toTrigger)) {
                StoryboardVideoGridGenerateRequest req = new StoryboardVideoGridGenerateRequest();
                req.setStoryboardIds(batchIds);
                req.setModelName(strVal(chainNext.get("modelName")));
                req.setAspectRatio(strVal(chainNext.get("aspectRatio")));
                req.setResolution(strVal(chainNext.get("resolution")));
                if (chainNext.get("durationSeconds") instanceof Number n) {
                    req.setDurationSeconds(n.intValue());
                }
                if (chainNext.get("generateAudio") instanceof Boolean b) {
                    req.setGenerateAudio(b);
                }
                StoryboardVideoGenerateVO vo = executeRootChainSubmission(
                        promptTaskId,
                        slotReservation,
                        handoffToken,
                        () -> storyboardVideoGenerationService.generateVideoFromGrid(
                                req, userId, true, slotReservation));
                Long childTaskId = Objects.isNull(vo) ? null : vo.getTaskId();
                ensureChildTaskCreated(promptTaskId, batchIds, childTaskId);
                childTaskIds.add(childTaskId);
                submittedShots.addAll(batchIds);
            }
        } catch (RuntimeException e) {
            releaseShots(promptTaskId, remainingShots(toTrigger, submittedShots));
            throw new ChainSubmitException(CHILD_TASK_TYPE_VIDEO, childTaskIds, e);
        }
        log.info(Messages.get(
                "log.application_core.storyboard.service.impl.storyboard_step_chain_service.13",
                promptTaskId,
                toTrigger.size(),
                childTaskIds,
                userId));
    }

    private void releaseAfterHandoff(Long promptTaskId, List<Long> childTaskIds) {
        batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(promptTaskId));
        if (CollectionUtil.isNotEmpty(childTaskIds)) {
            Long lastChildTaskId = childTaskIds.get(childTaskIds.size() - 1);
            batchTaskSlotService.releaseForTask(extractTaskService.selectRightHandExtractTaskById(lastChildTaskId));
        }
    }

    private <T> T executeRootChainSubmission(
            Long promptTaskId, BatchTaskSlotReservation reservation, String handoffToken, Supplier<T> submission) {
        return batchParentSubmissionGuard.execute(promptTaskId, () -> {
            if (taskCancelFlagManager.isCancelled(promptTaskId)) {
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.25"));
            }
            RightHandExtractTask root = extractTaskService.selectRightHandExtractTaskById(promptTaskId);
            if (root == null || isChainCancelled(root.getResultData())) {
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.25"));
            }
            BatchTaskSlotReservation currentReservation = batchTaskSlotService.reservationFromTask(root);
            if (currentReservation == null
                    || !Objects.equals(reservation.ownerToken(), currentReservation.ownerToken())
                    || !Objects.equals(reservation.projectId(), currentReservation.projectId())
                    || !Objects.equals(reservation.episodeId(), currentReservation.episodeId())) {
                throw new ServiceException(
                        Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.25"));
            }
            batchTaskSlotService.renewHandoff(reservation, handoffToken);
            return submission.get();
        });
    }

    private List<Long> filterReadyShots(String type, List<Long> storyboardIds) {
        if (CHAIN_TYPE_IMAGE.equals(type)) {
            return filterByPrompt(storyboardIds, RightHandStoryboard::getImagePrompt);
        }
        if (CHAIN_TYPE_VIDEO.equals(type)) {
            return filterByPrompt(storyboardIds, RightHandStoryboard::getVideoPrompt);
        }
        if (CHAIN_TYPE_VIDEO_IMAGE.equals(type) || CHAIN_TYPE_VIDEO_GRID.equals(type)) {
            return filterByPrompt(storyboardIds, RightHandStoryboard::getVideoPromptImage);
        }
        return new ArrayList<>();
    }

    private boolean isSupportedChainType(String type) {
        return CHAIN_TYPE_IMAGE.equals(type)
                || CHAIN_TYPE_VIDEO.equals(type)
                || CHAIN_TYPE_VIDEO_IMAGE.equals(type)
                || CHAIN_TYPE_VIDEO_GRID.equals(type);
    }

    private PersistedChainChildren loadPersistedChainChildren(
            RightHandExtractTask root, BatchTaskSlotReservation reservation, String chainType) {
        if (!isSupportedChainType(chainType)) {
            return new PersistedChainChildren(new LinkedHashSet<>(), new ArrayList<>());
        }
        String childTaskType = CHAIN_TYPE_IMAGE.equals(chainType) ? CHILD_TASK_TYPE_IMAGE : CHILD_TASK_TYPE_VIDEO;
        List<RightHandExtractTask> candidates = extractTaskService.list(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId, RightHandExtractTask::getProjectId,
                                RightHandExtractTask::getEpisodeId, RightHandExtractTask::getInputSnapshot)
                        .eq(RightHandExtractTask::getUserId, root.getUserId())
                        .eq(RightHandExtractTask::getProjectId, reservation.projectId())
                        .eq(RightHandExtractTask::getEpisodeId, reservation.episodeId())
                        .eq(RightHandExtractTask::getTaskType, childTaskType)
                        .eq(RightHandExtractTask::getDelFlag, "0"));
        Set<Long> coveredShots = new LinkedHashSet<>();
        List<Long> childTaskIds = new ArrayList<>();
        for (RightHandExtractTask child : candidates) {
            BatchTaskSlotReservation childReservation = batchTaskSlotService.reservationFromTask(child);
            if (childReservation == null || !Objects.equals(reservation.ownerToken(), childReservation.ownerToken())) {
                continue;
            }
            Set<Long> childShots = parseChildStoryboardIds(child);
            if (childShots.isEmpty()) {
                log.error(Messages.get(
                        "log.application_core.storyboard.service.impl.storyboard_step_chain_service.14",
                        root.getId(),
                        child.getId()));
                throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.2"));
            }
            coveredShots.addAll(childShots);
            childTaskIds.add(child.getId());
        }
        return new PersistedChainChildren(coveredShots, childTaskIds);
    }

    private Set<Long> parseChildStoryboardIds(RightHandExtractTask child) {
        Set<Long> storyboardIds = new LinkedHashSet<>();
        try {
            JsonNode snapshot = OBJECT_MAPPER.readTree(child.getInputSnapshot());
            collectStoryboardIds(snapshot.path("storyboardIds"), storyboardIds);
            collectStoryboardIds(snapshot.path("shots"), storyboardIds);
            collectStoryboardIds(snapshot.path("allShots"), storyboardIds);
            return storyboardIds;
        } catch (Exception ex) {
            log.error(
                    Messages.get(
                            "log.application_core.storyboard.service.impl.storyboard_step_chain_service.15",
                            child.getId()),
                    ex);
            throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.2"));
        }
    }

    private void collectStoryboardIds(JsonNode values, Set<Long> target) {
        if (!values.isArray()) {
            return;
        }
        for (JsonNode value : values) {
            if (value.canConvertToLong()) {
                target.add(value.asLong());
            } else if (value.isObject() && value.path("storyboardId").canConvertToLong()) {
                target.add(value.path("storyboardId").asLong());
            } else {
                throw new ServiceException(Messages.get("error.application_core.rps.queue.batch_task_slot_service.2"));
            }
        }
    }

    private void backfillClaimedShots(Long promptTaskId, Set<Long> storyboardIds) {
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return;
        }
        String key = REDIS_CHAIN_SHOTS_PREFIX + promptTaskId;
        redisCache
                .redisTemplate
                .opsForSet()
                .add(key, storyboardIds.stream().map(String::valueOf).toArray());
        redisCache.redisTemplate.expire(key, CHAIN_ONCE_TTL_SECONDS, TimeUnit.SECONDS);
    }

    private record PersistedChainChildren(Set<Long> storyboardIds, List<Long> childTaskIds) {}

    private List<Long> parseExistingChainChildTaskIds(String resultData) {
        List<Long> childTaskIds = new ArrayList<>();
        if (StrUtil.isBlank(resultData)) {
            return childTaskIds;
        }
        try {
            JsonNode values = OBJECT_MAPPER.readTree(resultData).path("chainChildTaskIds");
            if (values.isArray()) {
                for (JsonNode value : values) {
                    if (value.canConvertToLong() && !childTaskIds.contains(value.asLong())) {
                        childTaskIds.add(value.asLong());
                    }
                }
            }
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.16", ex.getMessage()));
        }
        return childTaskIds;
    }

    private boolean isChainCancelled(String resultData) {
        if (StrUtil.isBlank(resultData)) {
            return false;
        }
        try {
            return OBJECT_MAPPER.readTree(resultData).path("chainCancelled").asBoolean(false);
        } catch (Exception ex) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.17", ex.getMessage()));
            return true;
        }
    }

    private List<List<Long>> splitBatches(List<Long> ids) {
        List<List<Long>> batches = new ArrayList<>();
        if (CollectionUtil.isEmpty(ids)) {
            return batches;
        }
        for (int i = 0; i < ids.size(); i += CHAIN_CHILD_BATCH_SIZE) {
            int end = Math.min(i + CHAIN_CHILD_BATCH_SIZE, ids.size());
            batches.add(new ArrayList<>(ids.subList(i, end)));
        }
        return batches;
    }

    private List<Long> remainingShots(List<Long> allShots, List<Long> submittedShots) {
        List<Long> remaining = new ArrayList<>();
        if (CollectionUtil.isEmpty(allShots)) {
            return remaining;
        }
        for (Long shotId : allShots) {
            if (Objects.nonNull(shotId) && (submittedShots == null || !submittedShots.contains(shotId))) {
                remaining.add(shotId);
            }
        }
        return remaining;
    }

    private List<Long> claimUntriggeredShots(Long promptTaskId, List<Long> readyShots) {
        if (CollectionUtil.isEmpty(readyShots)) {
            return new ArrayList<>();
        }
        String key = REDIS_CHAIN_SHOTS_PREFIX + promptTaskId;
        List<Long> claimed = new ArrayList<>();
        for (Long sid : readyShots) {
            if (Objects.isNull(sid)) {
                continue;
            }
            Long added = redisCache.redisTemplate.opsForSet().add(key, String.valueOf(sid));
            if (added != null && added > 0L) {
                claimed.add(sid);
            }
        }
        redisCache.redisTemplate.expire(key, CHAIN_ONCE_TTL_SECONDS, TimeUnit.SECONDS);
        return claimed;
    }

    private void ensureChildTaskCreated(Long promptTaskId, List<Long> shots, Long childTaskId) {
        if (Objects.nonNull(childTaskId)) {
            return;
        }
        releaseShots(promptTaskId, shots);
        throw new IllegalStateException(
                Messages.get("error.application_core.storyboard.service.impl.storyboard_step_chain_service.1"));
    }

    private void releaseShots(Long promptTaskId, List<Long> shots) {
        if (CollectionUtil.isEmpty(shots)) {
            return;
        }
        try {
            String key = REDIS_CHAIN_SHOTS_PREFIX + promptTaskId;
            redisCache
                    .redisTemplate
                    .opsForSet()
                    .remove(key, shots.stream().map(String::valueOf).toArray());
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.18",
                    promptTaskId,
                    shots));
        }
    }

    private void recordChildImageTask(Long promptTaskId, StoryboardImageGenerateVO vo) {
        if (Objects.isNull(vo) || Objects.isNull(vo.getTaskId())) {
            return;
        }
        try {
            String key = REDIS_CHAIN_CHILD_IMAGE_PREFIX + promptTaskId;
            redisCache.redisTemplate.opsForList().rightPush(key, String.valueOf(vo.getTaskId()));
            redisCache.redisTemplate.expire(key, CHAIN_ONCE_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.storyboard.service.impl.storyboard_step_chain_service.19",
                    promptTaskId,
                    vo.getTaskId()));
        }
    }

    private List<Long> filterByPrompt(List<Long> storyboardIds, Function<RightHandStoryboard, String> promptGetter) {
        List<Long> ready = new ArrayList<>();
        if (CollectionUtil.isEmpty(storyboardIds)) {
            return ready;
        }
        List<RightHandStoryboard> storyboards = rightHandStoryboardService.list(
                com.baomidou.mybatisplus.core.toolkit.Wrappers.<RightHandStoryboard>lambdaQuery()
                        .select(
                                RightHandStoryboard::getId, RightHandStoryboard::getImagePrompt,
                                RightHandStoryboard::getVideoPrompt, RightHandStoryboard::getVideoPromptImage)
                        .in(RightHandStoryboard::getId, storyboardIds));
        Map<Long, RightHandStoryboard> byId = new java.util.HashMap<>();
        for (RightHandStoryboard sb : storyboards) {
            byId.put(sb.getId(), sb);
        }
        for (Long sid : storyboardIds) {
            RightHandStoryboard sb = byId.get(sid);
            if (Objects.isNull(sb)) {
                continue;
            }
            if (StrUtil.isNotBlank(promptGetter.apply(sb))) {
                ready.add(sid);
            }
        }
        return ready;
    }

    private static class ChainSubmitException extends RuntimeException {
        private final String childTaskType;
        private final List<Long> childTaskIds;

        ChainSubmitException(String childTaskType, List<Long> childTaskIds, Throwable cause) {
            super(cause);
            this.childTaskType = childTaskType;
            this.childTaskIds = new ArrayList<>();
            if (CollectionUtil.isNotEmpty(childTaskIds)) {
                this.childTaskIds.addAll(childTaskIds);
            }
        }

        String getChildTaskType() {
            return childTaskType;
        }

        List<Long> getChildTaskIds() {
            return childTaskIds;
        }
    }

    private String strVal(Object v) {
        return v == null ? null : String.valueOf(v);
    }
}
