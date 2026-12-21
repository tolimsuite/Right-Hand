package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.ErrorNormalizer;
import cn.tolim.righthand.application.core.common.error.TaskErrorCode;
import cn.tolim.righthand.application.core.common.error.TaskErrorPresentation;
import cn.tolim.righthand.application.core.common.error.TaskErrorResult;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.media.event.MediaParentReconcileEvent;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.platform.service.IRightHandMediaTaskService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardImageGenerationService;
import cn.tolim.righthand.application.core.storyboard.service.IStoryboardVideoGenerationService;
import cn.tolim.righthand.communal.core.redis.RedisCache;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ArrayNode;
import com.fasterxml.jackson.databind.node.ObjectNode;
import jakarta.annotation.Resource;
import java.util.ArrayList;
import java.util.Collections;
import java.util.HashSet;
import java.util.LinkedHashMap;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import lombok.extern.slf4j.Slf4j;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.ApplicationEventPublisher;
import org.springframework.context.annotation.Lazy;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Component;

@Slf4j
@Component
public class MediaGenFanInSupport {
    public static final long BIZ_SEQ_PARENT_FACTOR = 1_000_000L;

    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();

    private static final String REDIS_FAIL_PREFIX = "media:fanin:fail:";
    private static final String REDIS_FAILURE_MESSAGE_PREFIX = "media:fanin:failure-message:";
    private static final String REDIS_FINAL_PREFIX = "media:fanin:final:";
    private static final long FANIN_TTL_SECONDS = 6L * 3600L;
    private static final int FAILURE_MESSAGE_MAX_LENGTH = 2000;
    private static final DefaultRedisScript<Long> SAVE_FAILURE_MESSAGE_SCRIPT = new DefaultRedisScript<>(
            "local current = redis.call('GET', KEYS[1]); "
                    + "if current then "
                    + "local delimiter = string.find(current, '\\n', 1, true); "
                    + "local oldPriority = 0; "
                    + "if delimiter then oldPriority = tonumber(string.sub(current, 1, delimiter - 1)) or 0; end; "
                    + "if oldPriority >= tonumber(ARGV[1]) then return 0; end; "
                    + "end; "
                    + "redis.call('SET', KEYS[1], ARGV[1] .. '\\n' .. ARGV[2], 'EX', ARGV[3]); "
                    + "return 1;",
            Long.class);

    @Resource
    private RedisCache redisCache;

    @Resource
    private StringRedisTemplate stringRedisTemplate;

    @Resource
    private TaskLeaseManager leaseManager;

    @Resource
    private IRightHandMediaTaskService mediaTaskService;

    @Resource
    private IRightHandExtractTaskService extractTaskService;

    @Resource
    private ApplicationEventPublisher eventPublisher;

    @Lazy
    @Autowired(required = false)
    private IStoryboardImageGenerationService imageGenerationService;

    @Lazy
    @Autowired(required = false)
    private IStoryboardVideoGenerationService videoGenerationService;

    private static final Set<String> ENCODED_FANIN_BIZ_TASK_TYPES =
            Set.of("storyboard_image_generate", "storyboard_video_generate");

    private static final Set<String> FANIN_PARENT_TASK_TYPES = Set.of(
            "storyboard_image_generate", "storyboard_video_generate",
            "storyboard_lip_sync_generate", "storyboard_lip_sync_single");

    private static final Set<String> DURABLE_WORKFLOW_TASK_TYPES =
            Set.of("storyboard_lip_sync_generate", "storyboard_lip_sync_single");

    public Long decodeParentTaskId(long bizSeq) {
        return bizSeq / BIZ_SEQ_PARENT_FACTOR;
    }

    public void renewParentLeaseIfFanIn(String bizTaskType, Long bizTaskId, Long parentTaskId) {
        if (Objects.nonNull(parentTaskId)) {
            renewParentLease(parentTaskId);
            return;
        }
        if (Objects.isNull(bizTaskId)
                || Objects.isNull(bizTaskType)
                || !ENCODED_FANIN_BIZ_TASK_TYPES.contains(bizTaskType)) {
            return;
        }
        try {
            leaseManager.touchLease(decodeParentTaskId(bizTaskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.1", bizTaskId), e);
        }
    }

    public boolean isFanInTaskType(String taskType) {
        return Objects.nonNull(taskType) && FANIN_PARENT_TASK_TYPES.contains(taskType);
    }

    public boolean isDurableWorkflowTaskType(String taskType) {
        return Objects.nonNull(taskType) && DURABLE_WORKFLOW_TASK_TYPES.contains(taskType);
    }

    public boolean hasInflightMedia(Long parentTaskId) {
        if (Objects.isNull(parentTaskId)) {
            return false;
        }
        try {
            long lo = Math.multiplyExact(parentTaskId, BIZ_SEQ_PARENT_FACTOR);
            long hi = Math.addExact(lo, BIZ_SEQ_PARENT_FACTOR);
            LambdaQueryWrapper<RightHandMediaTask> w = new LambdaQueryWrapper<>();
            w.and(q -> q.eq(RightHandMediaTask::getParentTaskId, parentTaskId)
                    .or(encoded -> encoded.ge(RightHandMediaTask::getBizTaskId, lo)
                            .lt(RightHandMediaTask::getBizTaskId, hi)
                            .in(RightHandMediaTask::getBizTaskType, ENCODED_FANIN_BIZ_TASK_TYPES)));
            w.ne(RightHandMediaTask::getStatus, "FAILED");
            w.and(q -> q.ne(RightHandMediaTask::getStatus, "SUCCEEDED")
                    .or()
                    .isNull(RightHandMediaTask::getOssUrl)
                    .or()
                    .eq(RightHandMediaTask::getOssUrl, ""));
            return mediaTaskService.count(w) > 0;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.2", parentTaskId), e);
            return true;
        }
    }

    public void renewParentLease(Long parentTaskId) {
        if (Objects.isNull(parentTaskId)) {
            return;
        }
        try {
            leaseManager.touchLease(parentTaskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.3", parentTaskId), e);
        }
    }

    public void reconcileFanInParent(Long parentTaskId, String taskType) {
        if (Objects.isNull(parentTaskId) || !isFanInTaskType(taskType)) {
            return;
        }
        if (isDurableWorkflowTaskType(taskType)) {
            eventPublisher.publishEvent(new MediaParentReconcileEvent(this, parentTaskId, taskType));
            return;
        }
        List<RightHandMediaTask> subs;
        try {
            long lo = Math.multiplyExact(parentTaskId, BIZ_SEQ_PARENT_FACTOR);
            long hi = Math.addExact(lo, BIZ_SEQ_PARENT_FACTOR);
            LambdaQueryWrapper<RightHandMediaTask> w = new LambdaQueryWrapper<>();
            w.ge(RightHandMediaTask::getBizTaskId, lo);
            w.lt(RightHandMediaTask::getBizTaskId, hi);
            w.in(RightHandMediaTask::getBizTaskType, ENCODED_FANIN_BIZ_TASK_TYPES);
            subs = mediaTaskService.list(w);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.4", parentTaskId), e);
            return;
        }
        if (Objects.isNull(subs) || subs.isEmpty()) {
            return;
        }
        boolean isVideo = "storyboard_video_generate".equals(taskType);
        for (RightHandMediaTask mt : subs) {
            try {
                String st = mt.getStatus();
                boolean succeeded = "SUCCEEDED".equals(st) && StrUtil.isNotBlank(mt.getOssUrl());
                boolean failed = "FAILED".equals(st);
                if (!succeeded && !failed) {
                    continue;
                }
                if (isVideo) {
                    if (Objects.nonNull(videoGenerationService)) {
                        videoGenerationService.onMediaVideoTaskTerminal(
                                mt.getId(), succeeded, succeeded ? mt.getOssUrl() : null);
                    }
                } else if (Objects.nonNull(imageGenerationService)) {
                    imageGenerationService.onMediaImageTaskTerminal(
                            mt.getId(), succeeded, succeeded ? mt.getOssUrl() : null);
                }
            } catch (Exception e) {
                log.warn(
                        Messages.get(
                                "log.application_core.rps.queue.media_gen_fan_in_support.5", parentTaskId, mt.getId()),
                        e);
            }
        }
        log.warn(Messages.get(
                "log.application_core.rps.queue.media_gen_fan_in_support.6", parentTaskId, taskType, subs.size()));
    }

    public void incrFail(Long taskId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        try {
            String key = REDIS_FAIL_PREFIX + taskId;
            Long v = redisCache.redisTemplate.opsForValue().increment(key);
            if (Objects.nonNull(v) && v == 1L) {
                redisCache.redisTemplate.expire(key, FANIN_TTL_SECONDS, TimeUnit.SECONDS);
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.7", taskId), e);
        }
    }

    public void incrFail(Long taskId, String errorMessage) {
        recordFirstFailureMessage(taskId, errorMessage);
        incrFail(taskId);
    }

    public void incrFail(Long taskId, Long storyboardId, int take, String executionTraceId, Throwable cause) {
        RightHandExtractTask parent = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(parent) || !Objects.equals(executionTraceId, parent.getBillingTraceId())) {
            throw new BatchTaskExecutionRejectedException();
        }
        TaskErrorResult error = ErrorNormalizer.normalize(String.valueOf(taskId), null, parent.getModelCode(), cause);
        try {
            ObjectNode result = StrUtil.isBlank(parent.getResultData())
                    ? OBJECT_MAPPER.createObjectNode()
                    : (ObjectNode) OBJECT_MAPPER.readTree(parent.getResultData());
            int runNo = currentRunNo(parent);
            ArrayNode failures = OBJECT_MAPPER.createArrayNode();
            for (JsonNode item : result.path("failedItems")) {
                if (item.path("runNo").asInt(0) != runNo) {
                    continue;
                }
                if (item.path("storyboardId").asLong() == storyboardId
                        && item.path("take").asInt() == take) {
                    return;
                }
                failures.add(item);
            }
            Map<String, Object> failure = failureItem(storyboardId, take, null, error);
            failure.put("runNo", runNo);
            failures.add(OBJECT_MAPPER.valueToTree(failure));
            result.set("failedItems", failures);
            boolean updated = extractTaskService.update(Wrappers.<RightHandExtractTask>lambdaUpdate()
                    .eq(RightHandExtractTask::getId, taskId)
                    .eq(RightHandExtractTask::getBillingTraceId, executionTraceId)
                    .in(RightHandExtractTask::getStatus, "PENDING", "PROCESSING")
                    .set(RightHandExtractTask::getResultData, result.toString())
                    .set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate())
                    .set(RightHandExtractTask::getUpdateBy, "system"));
            if (!updated) {
                throw new BatchTaskExecutionRejectedException();
            }
        } catch (BatchTaskExecutionRejectedException rejected) {
            throw rejected;
        } catch (Exception ex) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.rps.queue.media_gen_fan_in_support.1"), ex);
        }
        recordFirstFailureMessage(taskId, error.getUserMessage());
    }

    public List<Map<String, Object>> resolveFailureItems(RightHandExtractTask parent, String taskType) {
        Map<String, Map<String, Object>> items = new LinkedHashMap<>();
        try {
            if (StrUtil.isNotBlank(parent.getResultData())) {
                for (JsonNode item :
                        OBJECT_MAPPER.readTree(parent.getResultData()).path("failedItems")) {
                    if (item.path("runNo").asInt(0) != currentRunNo(parent)) {
                        continue;
                    }
                    TaskErrorResult error = TaskErrorSnapshot.read(item.toString());
                    if (Objects.isNull(error)) {
                        error = ErrorNormalizer.classifyByMessage(
                                item.path("errorMessage").asText());
                    }
                    Long storyboardId = item.path("storyboardId").asLong();
                    int take = item.path("take").asInt();
                    Long mediaTaskId = item.hasNonNull("mediaTaskId")
                            ? item.path("mediaTaskId").asLong()
                            : null;
                    items.put(storyboardId + ":" + take, failureItem(storyboardId, take, mediaTaskId, error));
                }
            }
            JsonNode snapshot = OBJECT_MAPPER.readTree(parent.getInputSnapshot());
            JsonNode shots = snapshot.path("allShots");
            if (!shots.isArray()) {
                shots = snapshot.path("shots");
            }
            long lower = Math.multiplyExact(parent.getId(), BIZ_SEQ_PARENT_FACTOR);
            List<RightHandMediaTask> tasks = mediaTaskService.list(Wrappers.<RightHandMediaTask>lambdaQuery()
                    .select(
                            RightHandMediaTask::getId,
                            RightHandMediaTask::getBizTaskId,
                            RightHandMediaTask::getStatus,
                            RightHandMediaTask::getModelName,
                            RightHandMediaTask::getErrorMessage,
                            RightHandMediaTask::getErrorDetailJson)
                    .ge(RightHandMediaTask::getBizTaskId, lower)
                    .lt(RightHandMediaTask::getBizTaskId, Math.addExact(lower, BIZ_SEQ_PARENT_FACTOR))
                    .eq(RightHandMediaTask::getBizTaskType, taskType)
                    .orderByDesc(RightHandMediaTask::getId));
            Set<Long> seen = new HashSet<>();
            for (RightHandMediaTask task : tasks) {
                if (!seen.add(task.getBizTaskId())) {
                    continue;
                }
                long offset = task.getBizTaskId() - lower;
                int ordinal = (int) (offset / 1000L);
                int take = (int) (offset % 1000L) + 1;
                if (!shots.isArray() || ordinal < 0 || ordinal >= shots.size()) {
                    continue;
                }
                Long storyboardId = shots.path(ordinal).path("storyboardId").asLong();
                String key = storyboardId + ":" + take;
                if ("FAILED".equals(task.getStatus())) {
                    items.putIfAbsent(
                            key, failureItem(storyboardId, take, task.getId(), TaskErrorSnapshot.fromTask(task)));
                }
            }
            for (Map<String, Object> item : items.values()) {
                item.put("runNo", currentRunNo(parent));
            }
            return new ArrayList<>(items.values());
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.8", parent.getId()), ex);
            throw new IllegalStateException(
                    Messages.get("error.application_core.rps.queue.media_gen_fan_in_support.2"), ex);
        }
    }

    private int currentRunNo(RightHandExtractTask parent) {
        try {
            return StrUtil.isBlank(parent.getInputSnapshot())
                    ? 0
                    : OBJECT_MAPPER
                            .readTree(parent.getInputSnapshot())
                            .path("runNo")
                            .asInt(0);
        } catch (Exception ex) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.rps.queue.media_gen_fan_in_support.3"), ex);
        }
    }

    private Map<String, Object> failureItem(Long storyboardId, int take, Long mediaTaskId, TaskErrorResult error) {
        Map<String, Object> item = new LinkedHashMap<>();
        item.put("storyboardId", storyboardId);
        item.put("take", take);
        item.put("mediaTaskId", mediaTaskId);
        item.put("errorCode", error.getErrorCode());
        item.put("errorType", error.getErrorType());
        item.put("errorSource", error.getErrorSource());
        item.put("errorMessage", error.getUserMessage());
        item.put("userMessage", error.getUserMessage());
        item.put("retryable", error.isRetryable());
        return item;
    }

    private void recordFirstFailureMessage(Long taskId, String errorMessage) {
        if (Objects.isNull(taskId) || StrUtil.isBlank(errorMessage)) {
            return;
        }
        try {
            String message = StrUtil.sub(errorMessage, 0, FAILURE_MESSAGE_MAX_LENGTH);
            TaskErrorResult classified = ErrorNormalizer.classifyByMessage(message);
            int priority = TaskErrorPresentation.specificity(classified);
            stringRedisTemplate.execute(
                    SAVE_FAILURE_MESSAGE_SCRIPT,
                    Collections.singletonList(REDIS_FAILURE_MESSAGE_PREFIX + taskId),
                    String.valueOf(priority),
                    message,
                    String.valueOf(FANIN_TTL_SECONDS));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.9", taskId), e);
        }
    }

    private String getFirstFailureMessage(Long taskId) {
        if (Objects.isNull(taskId)) {
            return null;
        }
        try {
            String value = stringRedisTemplate.opsForValue().get(REDIS_FAILURE_MESSAGE_PREFIX + taskId);
            if (Objects.isNull(value)) {
                return null;
            }
            String stored = value;
            int delimiter = stored.indexOf('\n');
            if (delimiter >= 0) {
                return stored.substring(delimiter + 1);
            }
            if (stored.length() >= 2 && stored.startsWith("\"") && stored.endsWith("\"")) {
                return OBJECT_MAPPER.readValue(stored, String.class);
            }
            return stored;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.10", taskId), e);
            return null;
        }
    }

    public int getFailCount(Long taskId) {
        if (Objects.isNull(taskId)) {
            return 0;
        }
        try {
            Object v = redisCache.redisTemplate.opsForValue().get(REDIS_FAIL_PREFIX + taskId);
            return (Objects.isNull(v) ? 0 : Integer.parseInt(String.valueOf(v))) + submissionFailureCount(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.11", taskId), e);
            return submissionFailureCount(taskId);
        }
    }

    private int submissionFailureCount(Long taskId) {
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(taskId);
        if (Objects.isNull(task) || StrUtil.isBlank(task.getResultData())) {
            return 0;
        }
        try {
            int count = 0;
            for (JsonNode item : OBJECT_MAPPER.readTree(task.getResultData()).path("failedItems")) {
                if (!item.hasNonNull("mediaTaskId")
                        && item.path("take").asInt() > 0
                        && item.path("runNo").asInt(0) == currentRunNo(task)) {
                    count++;
                }
            }
            return count;
        } catch (Exception ex) {
            throw new IllegalStateException(
                    Messages.get("error.application_core.rps.queue.media_gen_fan_in_support.4"), ex);
        }
    }

    public TaskErrorResult resolveRepresentativeFailure(Long parentTaskId, String taskType, String fallbackModelCode) {
        if (Objects.isNull(parentTaskId)) {
            return TaskErrorResult.of(TaskErrorCode.AI_GENERATION_FAILED, "子任务全部失败");
        }
        RightHandExtractTask parent = extractTaskService.selectRightHandExtractTaskById(parentTaskId);
        if (Objects.nonNull(parent)) {
            TaskErrorResult representative = null;
            for (Map<String, Object> item : resolveFailureItems(parent, taskType)) {
                TaskErrorResult candidate = TaskErrorSnapshot.read(toFailureJson(item));
                if (Objects.isNull(representative)
                        || TaskErrorPresentation.specificity(candidate)
                                > TaskErrorPresentation.specificity(representative)) {
                    representative = candidate;
                }
            }
            if (Objects.nonNull(representative)) {
                return representative;
            }
        }
        TaskErrorResult firstFallback = null;
        try {
            long lo = Math.multiplyExact(parentTaskId, BIZ_SEQ_PARENT_FACTOR);
            long hi = Math.addExact(lo, BIZ_SEQ_PARENT_FACTOR);
            LambdaQueryWrapper<RightHandMediaTask> wrapper = new LambdaQueryWrapper<>();
            wrapper.select(
                    RightHandMediaTask::getId,
                    RightHandMediaTask::getModelName,
                    RightHandMediaTask::getErrorMessage,
                    RightHandMediaTask::getErrorDetailJson,
                    RightHandMediaTask::getUpdateTime);
            wrapper.ge(RightHandMediaTask::getBizTaskId, lo);
            wrapper.lt(RightHandMediaTask::getBizTaskId, hi);
            if (StrUtil.isNotBlank(taskType)) {
                wrapper.eq(RightHandMediaTask::getBizTaskType, taskType);
            }
            wrapper.eq(RightHandMediaTask::getStatus, "FAILED");
            wrapper.isNotNull(RightHandMediaTask::getErrorMessage);
            wrapper.ne(RightHandMediaTask::getErrorMessage, "");
            wrapper.orderByDesc(RightHandMediaTask::getUpdateTime, RightHandMediaTask::getId);
            wrapper.last("LIMIT 50");
            List<RightHandMediaTask> failedTasks = mediaTaskService.list(wrapper);

            for (RightHandMediaTask failedTask : failedTasks) {
                String modelCode = StrUtil.blankToDefault(failedTask.getModelName(), fallbackModelCode);
                TaskErrorResult result = TaskErrorSnapshot.resolve(
                        failedTask.getErrorDetailJson(), modelCode, failedTask.getErrorMessage());
                if (!TaskErrorPresentation.isGeneric(result)) {
                    return result;
                }
                if (Objects.isNull(firstFallback)) {
                    firstFallback = result;
                }
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.12", parentTaskId), e);
        }
        String submittedFailureMessage = getFirstFailureMessage(parentTaskId);
        if (StrUtil.isNotBlank(submittedFailureMessage)) {
            TaskErrorResult submittedFailure =
                    ErrorNormalizer.classify(null, fallbackModelCode, -1, submittedFailureMessage);
            if (!TaskErrorPresentation.isGeneric(submittedFailure)) {
                return submittedFailure;
            }
            if (Objects.isNull(firstFallback)) {
                firstFallback = submittedFailure;
            }
        }
        if (Objects.nonNull(firstFallback)) {
            return firstFallback;
        }
        return TaskErrorResult.of(TaskErrorCode.AI_GENERATION_FAILED, "子任务全部失败");
    }

    private String toFailureJson(Map<String, Object> item) {
        try {
            return OBJECT_MAPPER.writeValueAsString(item);
        } catch (Exception ex) {
            throw new IllegalArgumentException(
                    Messages.get("error.application_core.rps.queue.media_gen_fan_in_support.5"), ex);
        }
    }

    public boolean tryWinFinalize(Long taskId) {
        try {
            Boolean won = redisCache
                    .redisTemplate
                    .opsForValue()
                    .setIfAbsent(REDIS_FINAL_PREFIX + taskId, "1", FANIN_TTL_SECONDS, TimeUnit.SECONDS);
            return Boolean.TRUE.equals(won);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.13", taskId), e);
            return false;
        }
    }

    public void cleanup(Long taskId) {
        if (Objects.isNull(taskId)) {
            return;
        }
        try {
            redisCache.redisTemplate.delete(REDIS_FAIL_PREFIX + taskId);
        } catch (Exception ignore) {
        }
        try {
            redisCache.redisTemplate.delete(REDIS_FAILURE_MESSAGE_PREFIX + taskId);
        } catch (Exception ignore) {
        }
        try {
            redisCache.redisTemplate.delete(REDIS_FINAL_PREFIX + taskId);
        } catch (Exception ignore) {
        }
    }

    public List<Long> parseBatchStoryboardIds(String inputSnapshot) {
        Set<Long> ids = new LinkedHashSet<>();
        if (StrUtil.isBlank(inputSnapshot)) {
            return new ArrayList<>();
        }
        try {
            JsonNode snapshot = OBJECT_MAPPER.readTree(inputSnapshot);
            appendStoryboardIds(snapshot.path("allShots"), ids);
            if (ids.isEmpty()) {
                appendStoryboardIds(snapshot.path("storyboardIds"), ids);
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.14", e.getMessage()));
        }
        return new ArrayList<>(ids);
    }

    private void appendStoryboardIds(JsonNode array, Set<Long> ids) {
        if (!array.isArray()) {
            return;
        }
        for (JsonNode item : array) {
            long storyboardId = item.isObject()
                    ? item.path("storyboardId").asLong(0L)
                    : (item.canConvertToLong() ? item.asLong() : 0L);
            if (storyboardId > 0) {
                ids.add(storyboardId);
            }
        }
    }

    public static final class ShotLockRef {
        public final long storyboardId;
        public final String lockToken;

        public ShotLockRef(long storyboardId, String lockToken) {
            this.storyboardId = storyboardId;
            this.lockToken = lockToken;
        }
    }

    public List<ShotLockRef> parseShotLocks(String inputSnapshot) {
        List<ShotLockRef> refs = new ArrayList<>();
        if (StrUtil.isBlank(inputSnapshot)) {
            return refs;
        }
        try {
            JsonNode shots = OBJECT_MAPPER.readTree(inputSnapshot).path("shots");
            if (shots.isArray()) {
                for (JsonNode s : shots) {
                    long sid = s.path("storyboardId").asLong(0L);
                    String token = s.path("lockToken").asText(null);
                    if (sid > 0 && StrUtil.isNotBlank(token)) {
                        refs.add(new ShotLockRef(sid, token));
                    }
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.media_gen_fan_in_support.15", e.getMessage()));
        }
        return refs;
    }
}
