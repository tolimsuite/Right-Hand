package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.collection.CollectionUtil;
import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.common.error.TaskErrorSnapshot;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.application.core.rps.dto.ExtractTaskMessage;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingContext;
import cn.tolim.righthand.application.core.rps.service.IExtractBillingService.ResumeBillingRecovery;
import cn.tolim.righthand.application.core.rps.sse.AssetExtractSseManager;
import cn.tolim.righthand.communal.utils.DateUtils;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.fasterxml.jackson.databind.DeserializationFeature;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.annotation.PostConstruct;
import jakarta.annotation.PreDestroy;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.Executors;
import java.util.concurrent.ScheduledExecutorService;
import java.util.concurrent.TimeUnit;
import java.util.concurrent.atomic.AtomicBoolean;
import java.util.function.Supplier;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.script.DefaultRedisScript;
import org.springframework.stereotype.Service;

@Slf4j
@Service
public class TaskQueueService {
    private static final ObjectMapper OBJECT_MAPPER =
            new ObjectMapper().configure(DeserializationFeature.FAIL_ON_UNKNOWN_PROPERTIES, false);

    private static final DefaultRedisScript<Long> WRITE_QUEUE_RECEIPT_SCRIPT = new DefaultRedisScript<>(
            "redis.call('SET', KEYS[1], ARGV[1]); " + "redis.call('ZADD', KEYS[2], ARGV[2], ARGV[3]); return 1",
            Long.class);

    private static final String STATUS_PENDING = "PENDING";
    private static final String STATUS_QUEUED = "QUEUED";
    private static final String STATUS_PROCESSING = "PROCESSING";
    private static final String STATUS_FINALIZING = "FINALIZING";
    private static final String STATUS_RECOVERING = "RECOVERING";
    private static final String DEL_FLAG_NORMAL = "0";
    private static final String RESUME_STATE_PREPARED = "PREPARED";
    private static final String RESUME_STATE_FUNDS_FROZEN = "FUNDS_FROZEN";
    private static final String RESUME_STATE_DISPATCH_INTENT = "DISPATCH_INTENT";
    private static final String RESUME_STATE_ROLLBACK_REQUIRED = "ROLLBACK_REQUIRED";
    private static final String LEGACY_MQ_RECEIPT_PREFIX = "taskq:legacy-mq-receipt:";
    private static final String DISPATCH_ACCEPTED_PREFIX = "taskq:dispatch-accepted:";
    private static final long MQ_DELIVERY_RECEIPT_MAX_AGE_MS = TimeUnit.HOURS.toMillis(6);
    private static final long MQ_CONSUMER_DISPATCH_LOCK_WAIT_SECONDS = 10L;
    private static final long WORKER_CLAIM_LOCK_WAIT_SECONDS = 5L;

    private static final Set<String> TERMINAL_STATUS = Set.of("SUCCEEDED", "FAILED", "CANCELLED", "PARTIAL_FAILED");

    private static final Set<String> MQ_CONSUMER_TASK_TYPES = Set.of(
            "asset_extract",
            "image_upscale",
            "form_generate_batch",
            "form_image_batch",
            "form_card_image_batch",
            "storyboard_script_batch",
            "storyboard_image_prompt_batch",
            "storyboard_video_prompt_batch");

    private static final Set<String> LOCAL_QUEUE_CLAIM_TASK_TYPES =
            Set.of("asset_extract", "storyboard_image_prompt_batch", "storyboard_video_prompt_batch");

    private static final ThreadLocal<LocalDispatchContext> LOCAL_DISPATCH_CONTEXT = new ThreadLocal<>();

    private record LocalDispatchContext(Long taskId, String dispatchToken) {}

    private static final int MAX_DRAIN_SCAN = 1000;

    private static final long PRIORITY_WEIGHT = 86_400_000L;

    @Autowired
    private StringRedisTemplate stringRedisTemplate;

    @Autowired
    private RedissonClient redissonClient;

    @Autowired
    private TaskSlotManager slotManager;

    @Autowired
    private TaskLeaseManager leaseManager;

    @Autowired
    private TaskConcurrencyConfig concurrencyConfig;

    @Autowired
    private IRightHandExtractTaskService extractTaskService;

    @Autowired
    private AssetExtractSseManager sseManager;

    @Autowired
    private cn.tolim.righthand.application.core.rps.service.IExtractBillingService extractBillingService;

    @Autowired(required = false)
    private List<TaskDispatchExecutor> dispatchExecutors;

    @Autowired
    private LocalJobRegistry localJobRegistry;

    @org.springframework.beans.factory.annotation.Autowired(required = false)
    @org.springframework.context.annotation.Lazy
    private QueueTaskFinalizer taskFinalizer;

    private final Map<String, TaskDispatchExecutor> executorByMode = new ConcurrentHashMap<>();

    private ScheduledExecutorService dispatchExecutor;

    private final AtomicBoolean ticking = new AtomicBoolean(false);

    private final AtomicBoolean singleKeyReceiptMode = new AtomicBoolean(false);

    @PostConstruct
    public void initDispatchExecutor() {
        dispatchExecutor = Executors.newSingleThreadScheduledExecutor(r -> {
            Thread t = new Thread(r, "taskq-dispatch");
            t.setDaemon(true);
            return t;
        });
        log.info(Messages.get("log.application_core.rps.queue.task_queue_service.1"));
    }

    @PreDestroy
    public void destroyDispatchExecutor() {
        if (dispatchExecutor != null) {
            dispatchExecutor.shutdownNow();
        }
    }

    private Map<String, TaskDispatchExecutor> executors() {
        if (executorByMode.isEmpty() && CollectionUtil.isNotEmpty(dispatchExecutors)) {
            for (TaskDispatchExecutor exec : dispatchExecutors) {
                executorByMode.put(exec.dispatchMode(), exec);
            }
        }
        return executorByMode;
    }

    public void triggerDispatch() {
        submitTick(0L);
    }

    private void wakeup() {
        submitTick(50L);
    }

    private void submitTick(long delayMs) {
        ScheduledExecutorService exec = dispatchExecutor;
        if (exec == null || exec.isShutdown()) {
            return;
        }
        try {
            if (delayMs > 0) {
                exec.schedule(this::runTick, delayMs, TimeUnit.MILLISECONDS);
            } else {
                exec.execute(this::runTick);
            }
        } catch (Exception e) {
            log.debug(Messages.get("log.application_core.rps.queue.task_queue_service.2", e.getMessage()));
        }
    }

    private void runTick() {
        if (!ticking.compareAndSet(false, true)) {
            return;
        }
        try {
            dispatchTick();
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.3"), e);
        } finally {
            ticking.set(false);
        }
    }

    public boolean submitMqTask(
            Long taskId, Long projectId, Long episodeId, Long userId, String modelCode, String taskType) {
        QueuedTaskContext ctx = QueuedTaskContext.builder()
                .taskId(taskId)
                .projectId(projectId)
                .episodeId(episodeId)
                .userId(userId)
                .modelCode(modelCode)
                .taskType(taskType)
                .dispatchMode(MqTaskDispatchExecutor.MODE)
                .build();
        return enqueue(ctx);
    }

    public boolean submitMqTaskNow(
            Long taskId, Long projectId, Long episodeId, Long userId, String modelCode, String taskType) {
        return submitMqTaskNow(taskId, projectId, episodeId, userId, modelCode, taskType, null);
    }

    public boolean submitMqTaskNow(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String taskType,
            String dispatchToken) {
        QueuedTaskContext ctx = QueuedTaskContext.builder()
                .taskId(taskId)
                .projectId(projectId)
                .episodeId(episodeId)
                .userId(userId)
                .modelCode(modelCode)
                .taskType(taskType)
                .dispatchMode(MqTaskDispatchExecutor.MODE)
                .dispatchToken(dispatchToken)
                .build();
        return doEnqueue(ctx);
    }

    public boolean submitLocalTask(
            Long taskId, Long projectId, Long episodeId, Long userId, String modelCode, String taskType, Runnable job) {
        QueuedTaskContext ctx = QueuedTaskContext.builder()
                .taskId(taskId)
                .projectId(projectId)
                .episodeId(episodeId)
                .userId(userId)
                .modelCode(modelCode)
                .taskType(taskType)
                .dispatchMode(LocalTaskDispatchExecutor.MODE)
                .ownerInstanceId(leaseManager.getInstanceId())
                .build();
        return enqueueLocal(ctx, job);
    }

    public boolean submitLocalTaskNow(
            Long taskId, Long projectId, Long episodeId, Long userId, String modelCode, String taskType, Runnable job) {
        return submitLocalTaskNow(taskId, projectId, episodeId, userId, modelCode, taskType, job, null);
    }

    public boolean submitLocalTaskNow(
            Long taskId,
            Long projectId,
            Long episodeId,
            Long userId,
            String modelCode,
            String taskType,
            Runnable job,
            String dispatchToken) {
        QueuedTaskContext ctx = QueuedTaskContext.builder()
                .taskId(taskId)
                .projectId(projectId)
                .episodeId(episodeId)
                .userId(userId)
                .modelCode(modelCode)
                .taskType(taskType)
                .dispatchMode(LocalTaskDispatchExecutor.MODE)
                .dispatchToken(dispatchToken)
                .ownerInstanceId(leaseManager.getInstanceId())
                .build();
        return doEnqueueLocal(ctx, job);
    }

    public String currentLocalDispatchToken(Long taskId) {
        LocalDispatchContext context = LOCAL_DISPATCH_CONTEXT.get();
        return context != null && Objects.equals(taskId, context.taskId()) ? context.dispatchToken() : null;
    }

    public boolean claimTaskForExecution(Long taskId, String dispatchToken) {
        if (taskId == null || StrUtil.isBlank(dispatchToken)) {
            return false;
        }
        RLock lock = redissonClient.getLock(TaskQueueKeys.dispatchLockKey(taskId));
        try {
            if (!lock.tryLock(WORKER_CLAIM_LOCK_WAIT_SECONDS, TimeUnit.SECONDS)) {
                log.info(Messages.get("log.application_core.rps.queue.task_queue_service.4", taskId));
                throw new ServiceException(
                        Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
            }
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.5", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.6", taskId), e);
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }

        try {
            LambdaUpdateWrapper<RightHandExtractTask> claim = Wrappers.lambdaUpdate();
            claim.eq(RightHandExtractTask::getId, taskId);
            claim.eq(RightHandExtractTask::getStatus, STATUS_PENDING);
            claim.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
            claim.set(RightHandExtractTask::getStatus, STATUS_PROCESSING);
            claim.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            if (extractTaskService.getBaseMapper().update(null, claim) == 0) {
                return false;
            }
            leaseManager.markActive(taskId);
            return true;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.7", taskId), e);
            throw new ServiceException(Messages.get("error.application_core.rps.queue.task_queue_service.1"));
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    public String resolveMqConsumerDispatchToken(ExtractTaskMessage message) {
        if (message == null || message.getTaskId() == null) {
            return null;
        }
        Long taskId = message.getTaskId();
        RLock lock = acquireMqConsumerDispatchLock(taskId);
        if (lock == null) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.8", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }
        try {
            RightHandExtractTask task = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId, RightHandExtractTask::getProjectId,
                                    RightHandExtractTask::getEpisodeId, RightHandExtractTask::getUserId,
                                    RightHandExtractTask::getModelCode, RightHandExtractTask::getTaskType,
                                    RightHandExtractTask::getStatus, RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (task == null || !STATUS_PENDING.equals(task.getStatus())) {
                return null;
            }

            QueuedTaskContext receipt = loadMqReceiptStrict(taskId);
            if (!matchesMqReceipt(message, task, receipt)) {
                log.info(Messages.get("log.application_core.rps.queue.task_queue_service.9", taskId));
                return null;
            }

            String messageToken = message.getDispatchToken();
            String persistedToken = task.getBillingTraceId();
            String receiptToken = receipt.getDispatchToken();
            if (StrUtil.isNotBlank(messageToken)) {
                return Objects.equals(messageToken, persistedToken) && Objects.equals(messageToken, receiptToken)
                        ? messageToken
                        : null;
            }

            String legacyReceiptKey = LEGACY_MQ_RECEIPT_PREFIX + taskId;
            String normalizedLegacyToken = stringRedisTemplate.opsForValue().get(legacyReceiptKey);
            if (StrUtil.isNotBlank(receiptToken)) {
                return Objects.equals(receiptToken, persistedToken)
                                && Objects.equals(receiptToken, normalizedLegacyToken)
                        ? receiptToken
                        : null;
            }

            Double waitingScore =
                    stringRedisTemplate.opsForZSet().score(TaskQueueKeys.WAIT_ZSET, String.valueOf(taskId));
            if (waitingScore != null) {
                log.info(Messages.get("log.application_core.rps.queue.task_queue_service.10", taskId));
                throw new ServiceException(Messages.get("error.application_core.rps.queue.task_queue_service.2"));
            }

            if (StrUtil.isBlank(persistedToken)) {
                String generatedToken = UUID.randomUUID().toString().replace("-", "");
                LambdaUpdateWrapper<RightHandExtractTask> tokenUpdate = Wrappers.lambdaUpdate();
                tokenUpdate.eq(RightHandExtractTask::getId, taskId);
                tokenUpdate.eq(RightHandExtractTask::getStatus, STATUS_PENDING);
                if (persistedToken == null) {
                    tokenUpdate.isNull(RightHandExtractTask::getBillingTraceId);
                } else {
                    tokenUpdate.eq(RightHandExtractTask::getBillingTraceId, persistedToken);
                }
                tokenUpdate.set(RightHandExtractTask::getBillingTraceId, generatedToken);
                tokenUpdate.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                if (extractTaskService.getBaseMapper().update(null, tokenUpdate) == 0) {
                    log.info(Messages.get("log.application_core.rps.queue.task_queue_service.11", taskId));
                    throw new ServiceException(
                            Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
                }
                persistedToken = generatedToken;
            }

            receipt.setDispatchToken(persistedToken);
            stringRedisTemplate.opsForValue().set(legacyReceiptKey, persistedToken, 24, TimeUnit.HOURS);
            stringRedisTemplate
                    .opsForValue()
                    .set(TaskQueueKeys.ctxKey(taskId), OBJECT_MAPPER.writeValueAsString(receipt));
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.12", taskId));
            return persistedToken;
        } catch (ServiceException e) {
            throw e;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.13", taskId), e);
            throw new ServiceException(Messages.get("error.application_core.rps.queue.task_queue_service.3"));
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    private QueuedTaskContext loadMqReceiptStrict(Long taskId) throws Exception {
        String json = stringRedisTemplate.opsForValue().get(TaskQueueKeys.ctxKey(taskId));
        if (StrUtil.isBlank(json)) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.14", taskId));
            throw new ServiceException(Messages.get("error.application_core.rps.queue.task_queue_service.4"));
        }
        return OBJECT_MAPPER.readValue(json, QueuedTaskContext.class);
    }

    private boolean matchesMqReceipt(ExtractTaskMessage message, RightHandExtractTask task, QueuedTaskContext receipt) {
        return receipt != null
                && MqTaskDispatchExecutor.MODE.equals(receipt.getDispatchMode())
                && Objects.equals(task.getId(), message.getTaskId())
                && Objects.equals(task.getProjectId(), message.getProjectId())
                && Objects.equals(task.getEpisodeId(), message.getEpisodeId())
                && Objects.equals(task.getUserId(), message.getUserId())
                && Objects.equals(task.getModelCode(), message.getModelCode())
                && Objects.equals(task.getTaskType(), message.getTaskType())
                && Objects.equals(task.getId(), receipt.getTaskId())
                && Objects.equals(task.getProjectId(), receipt.getProjectId())
                && Objects.equals(task.getEpisodeId(), receipt.getEpisodeId())
                && Objects.equals(task.getUserId(), receipt.getUserId())
                && Objects.equals(task.getModelCode(), receipt.getModelCode())
                && Objects.equals(task.getTaskType(), receipt.getTaskType());
    }

    public boolean isCurrentCycleLive(Long taskId, String status, String dispatchToken) {
        if (taskId == null) {
            return false;
        }
        RLock lock = acquireDispatchLock(taskId);
        if (lock == null) {
            return true;
        }
        try {
            RightHandExtractTask task = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId,
                                    RightHandExtractTask::getStatus,
                                    RightHandExtractTask::getBillingTraceId,
                                    RightHandExtractTask::getUpdateTime)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (task == null
                    || !Objects.equals(status, task.getStatus())
                    || !TaskCycleLivenessPolicy.matches(status, dispatchToken, task.getBillingTraceId())) {
                return false;
            }

            if (STATUS_PROCESSING.equals(status) || STATUS_FINALIZING.equals(status)) {
                return leaseManager.isAlive(taskId);
            }
            QueuedTaskContext ctx = loadCtx(taskId);
            if (ctx == null
                    || !Objects.equals(taskId, ctx.getTaskId())
                    || !Objects.equals(dispatchToken, ctx.getDispatchToken())) {
                return false;
            }

            boolean waiting;
            try {
                waiting =
                        stringRedisTemplate.opsForZSet().score(TaskQueueKeys.WAIT_ZSET, String.valueOf(taskId)) != null;
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.15", taskId), e);
                return true;
            }

            boolean localMode = LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode());
            String localOwner = null;
            if (localMode) {
                localOwner = ctx.getOwnerInstanceId();
                if (StrUtil.isBlank(localOwner) || !leaseManager.isInstanceAlive(localOwner)) {
                    return false;
                }
                if (Objects.equals(localOwner, leaseManager.getInstanceId())
                        && STATUS_QUEUED.equals(status)
                        && !localJobRegistry.contains(taskId, ctx.getDispatchToken())) {
                    return false;
                }
            }

            if (STATUS_QUEUED.equals(status)) {
                return waiting;
            }
            if (STATUS_PENDING.equals(status)) {
                if (waiting) {
                    if (hasAcceptedDispatchReceipt(taskId, dispatchToken)) {
                        return true;
                    }
                    return !localMode
                            || !Objects.equals(localOwner, leaseManager.getInstanceId())
                            || localJobRegistry.contains(taskId, ctx.getDispatchToken());
                }
                if (localMode) {
                    return leaseManager.isAlive(taskId);
                }
                if (!MqTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())) {
                    return false;
                }

                long deliveredAt =
                        task.getUpdateTime() == null ? 0L : task.getUpdateTime().getTime();
                try {
                    Long acceptedAt = acceptedDispatchMillis(taskId, dispatchToken);
                    if (acceptedAt != null) {
                        deliveredAt = acceptedAt;
                    }
                } catch (Exception e) {
                    log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.16", taskId), e);
                    return true;
                }
                return deliveredAt > 0L && System.currentTimeMillis() - deliveredAt <= MQ_DELIVERY_RECEIPT_MAX_AGE_MS;
            }
            return false;
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    private boolean enqueueLocal(QueuedTaskContext ctx, Runnable job) {
        if (ctx == null || ctx.getTaskId() == null || job == null) {
            return false;
        }
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            boolean ok;
                            try {
                                ok = doEnqueueLocal(ctx, job);
                            } catch (Exception e) {
                                log.error(
                                        Messages.get(
                                                "log.application_core.rps.queue.task_queue_service.17",
                                                ctx.getTaskId()),
                                        e);
                                ok = false;
                            }
                            if (!ok) {
                                failEnqueue(ctx);
                            }
                        }
                    });
            return true;
        }
        return doEnqueueLocal(ctx, job);
    }

    private boolean doEnqueueLocal(QueuedTaskContext ctx, Runnable job) {
        Long taskId = ctx.getTaskId();
        RLock lock = acquireDispatchLock(taskId);
        if (lock == null) {
            return false;
        }
        try {
            if (!resolveAndValidateDispatchToken(ctx)) {
                return false;
            }
            localJobRegistry.register(taskId, ctx.getDispatchToken(), wrapLocalJob(ctx, job));
            boolean queued = doEnqueueLockHeld(ctx, true);
            if (!queued) {
                localJobRegistry.remove(taskId, ctx.getDispatchToken());
            }
            return queued;
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    public boolean enqueue(QueuedTaskContext ctx) {
        if (ctx == null || ctx.getTaskId() == null) {
            return false;
        }
        if (org.springframework.transaction.support.TransactionSynchronizationManager.isActualTransactionActive()) {
            final QueuedTaskContext fctx = ctx;
            org.springframework.transaction.support.TransactionSynchronizationManager.registerSynchronization(
                    new org.springframework.transaction.support.TransactionSynchronization() {
                        @Override
                        public void afterCommit() {
                            boolean ok;
                            try {
                                ok = doEnqueue(fctx);
                            } catch (Exception e) {
                                log.error(
                                        Messages.get(
                                                "log.application_core.rps.queue.task_queue_service.18",
                                                fctx.getTaskId()),
                                        e);
                                ok = false;
                            }
                            if (!ok) {
                                failEnqueue(fctx);
                            }
                        }

                        @Override
                        public void afterCompletion(int status) {
                            if (status != STATUS_COMMITTED) {
                                try {
                                    localJobRegistry.remove(fctx.getTaskId(), fctx.getDispatchToken());
                                } catch (Exception ignore) {
                                }
                            }
                        }
                    });
            return true;
        }
        return doEnqueue(ctx);
    }

    private boolean doEnqueue(QueuedTaskContext ctx) {
        Long taskId = ctx.getTaskId();
        RLock lock = acquireDispatchLock(taskId);
        if (lock == null) {
            return false;
        }
        try {
            return doEnqueueLockHeld(ctx, false);
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    private boolean doEnqueueLockHeld(QueuedTaskContext ctx, boolean tokenResolved) {
        Long taskId = ctx.getTaskId();
        if (!tokenResolved && !resolveAndValidateDispatchToken(ctx)) {
            return false;
        }
        long now = System.currentTimeMillis();
        ctx.setEnqueueMillis(now);

        LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
        upd.eq(RightHandExtractTask::getId, taskId);
        upd.eq(RightHandExtractTask::getStatus, STATUS_PENDING);
        upd.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
        upd.set(RightHandExtractTask::getStatus, STATUS_QUEUED);
        upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, upd);
        if (rows == 0) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.19", taskId));
            return false;
        }

        try {
            double score = computeScore(now, 0);
            writeQueueReceipt(ctx, score);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.20", taskId), e);
            clearQueueReceiptLockHeld(taskId, ctx.getDispatchToken(), false);
            LambdaUpdateWrapper<RightHandExtractTask> rb = Wrappers.lambdaUpdate();
            rb.eq(RightHandExtractTask::getId, taskId);
            rb.eq(RightHandExtractTask::getStatus, STATUS_QUEUED);
            rb.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
            rb.set(RightHandExtractTask::getStatus, STATUS_PENDING);
            rb.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            try {
                extractTaskService.getBaseMapper().update(null, rb);
            } catch (Exception ignore) {
            }
            return false;
        }

        try {
            pushQueuedEventLockHeld(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.21", taskId), e);
        }
        log.info(Messages.get(
                "log.application_core.rps.queue.task_queue_service.22", taskId, ctx.getUserId(), ctx.getModelCode()));
        try {
            wakeup();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.23", taskId), e);
        }
        return true;
    }

    private boolean resolveAndValidateDispatchToken(QueuedTaskContext ctx) {
        Long taskId = ctx.getTaskId();
        RightHandExtractTask task = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (task == null || !STATUS_PENDING.equals(task.getStatus())) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.24", taskId));
            return false;
        }

        String requestedToken = ctx.getDispatchToken();
        String persistedToken = task.getBillingTraceId();
        if (StrUtil.isBlank(persistedToken)) {
            String generatedToken = StrUtil.isNotBlank(requestedToken)
                    ? requestedToken
                    : UUID.randomUUID().toString().replace("-", "");
            LambdaUpdateWrapper<RightHandExtractTask> tokenUpdate = Wrappers.lambdaUpdate();
            tokenUpdate.eq(RightHandExtractTask::getId, taskId);
            tokenUpdate.eq(RightHandExtractTask::getStatus, STATUS_PENDING);
            if (persistedToken == null) {
                tokenUpdate.isNull(RightHandExtractTask::getBillingTraceId);
            } else {
                tokenUpdate.eq(RightHandExtractTask::getBillingTraceId, persistedToken);
            }
            tokenUpdate.set(RightHandExtractTask::getBillingTraceId, generatedToken);
            tokenUpdate.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            int rows = extractTaskService.getBaseMapper().update(null, tokenUpdate);
            if (rows == 0) {
                RightHandExtractTask current = extractTaskService
                        .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                                .select(
                                        RightHandExtractTask::getId,
                                        RightHandExtractTask::getStatus,
                                        RightHandExtractTask::getBillingTraceId)
                                .eq(RightHandExtractTask::getId, taskId)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (current == null
                        || !STATUS_PENDING.equals(current.getStatus())
                        || StrUtil.isBlank(current.getBillingTraceId())) {
                    return false;
                }
                persistedToken = current.getBillingTraceId();
            } else {
                persistedToken = generatedToken;
            }
        }

        if (StrUtil.isNotBlank(requestedToken) && !Objects.equals(requestedToken, persistedToken)) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.25", taskId));
            return false;
        }
        ctx.setDispatchToken(persistedToken);
        return true;
    }

    private Runnable wrapLocalJob(QueuedTaskContext ctx, Runnable delegate) {
        return () -> {
            Long taskId = ctx.getTaskId();
            String dispatchToken = ctx.getDispatchToken();
            if (StrUtil.isBlank(dispatchToken)) {
                log.error(Messages.get("log.application_core.rps.queue.task_queue_service.26", taskId));
                return;
            }

            if (LOCAL_QUEUE_CLAIM_TASK_TYPES.contains(ctx.getTaskType())) {
                if (!claimTaskForExecution(taskId, dispatchToken)) {
                    log.info(Messages.get("log.application_core.rps.queue.task_queue_service.27", taskId));
                    return;
                }
            } else {
                Long valid = extractTaskService.count(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .eq(RightHandExtractTask::getId, taskId)
                        .eq(RightHandExtractTask::getStatus, STATUS_PENDING)
                        .eq(RightHandExtractTask::getBillingTraceId, dispatchToken));
                if (valid == null || valid == 0L) {
                    log.info(Messages.get("log.application_core.rps.queue.task_queue_service.28", taskId));
                    return;
                }
            }

            LocalDispatchContext previous = LOCAL_DISPATCH_CONTEXT.get();
            LOCAL_DISPATCH_CONTEXT.set(new LocalDispatchContext(taskId, dispatchToken));
            try {
                delegate.run();
            } finally {
                if (previous == null) {
                    LOCAL_DISPATCH_CONTEXT.remove();
                } else {
                    LOCAL_DISPATCH_CONTEXT.set(previous);
                }
            }
        };
    }

    private void writeQueueReceipt(QueuedTaskContext ctx, double score) throws Exception {
        String serialized = OBJECT_MAPPER.writeValueAsString(ctx);
        if (!singleKeyReceiptMode.get()) {
            try {
                Long written = stringRedisTemplate.execute(
                        WRITE_QUEUE_RECEIPT_SCRIPT,
                        List.of(TaskQueueKeys.ctxKey(ctx.getTaskId()), TaskQueueKeys.WAIT_ZSET),
                        serialized,
                        String.valueOf(score),
                        String.valueOf(ctx.getTaskId()));
                if (!Objects.equals(written, 1L)) {
                    throw new IllegalStateException(
                            Messages.get("error.application_core.rps.queue.task_queue_service.5"));
                }
                return;
            } catch (Exception e) {
                if (!isCrossSlotError(e)) {
                    throw e;
                }
                singleKeyReceiptMode.set(true);
                log.info(Messages.get("log.application_core.rps.queue.task_queue_service.29"));
            }
        }

        String ctxKey = TaskQueueKeys.ctxKey(ctx.getTaskId());
        String member = String.valueOf(ctx.getTaskId());
        try {
            stringRedisTemplate.opsForValue().set(ctxKey, serialized);
            stringRedisTemplate.opsForZSet().add(TaskQueueKeys.WAIT_ZSET, member, score);
        } catch (Exception e) {
            try {
                stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
            } catch (Exception cleanupError) {
                log.warn(
                        Messages.get("log.application_core.rps.queue.task_queue_service.30", ctx.getTaskId()),
                        cleanupError);
            }
            try {
                stringRedisTemplate.delete(ctxKey);
            } catch (Exception cleanupError) {
                log.warn(
                        Messages.get("log.application_core.rps.queue.task_queue_service.31", ctx.getTaskId()),
                        cleanupError);
            }
            throw e;
        }
    }

    private boolean isCrossSlotError(Throwable error) {
        Throwable current = error;
        for (int depth = 0; current != null && depth < 12; depth++) {
            String message = current.getMessage();
            if (message != null) {
                String upper = message.toUpperCase(java.util.Locale.ROOT);
                if (upper.contains("CROSSSLOT") || upper.contains("SAME SLOT")) {
                    return true;
                }
            }
            current = current.getCause();
        }
        return false;
    }

    private void markDispatchAccepted(QueuedTaskContext ctx) {
        try {
            stringRedisTemplate
                    .opsForValue()
                    .set(
                            DISPATCH_ACCEPTED_PREFIX + ctx.getTaskId(),
                            ctx.getDispatchToken() + "|" + System.currentTimeMillis(),
                            24,
                            TimeUnit.HOURS);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.32", ctx.getTaskId()), e);
        }
    }

    private boolean hasAcceptedDispatchReceipt(Long taskId, String dispatchToken) {
        if (taskId == null || StrUtil.isBlank(dispatchToken)) {
            return false;
        }
        try {
            String receipt = stringRedisTemplate.opsForValue().get(DISPATCH_ACCEPTED_PREFIX + taskId);
            return matchesAcceptedDispatchReceipt(receipt, dispatchToken);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.33", taskId), e);
            return false;
        }
    }

    private Long acceptedDispatchMillis(Long taskId, String dispatchToken) {
        String receipt = stringRedisTemplate.opsForValue().get(DISPATCH_ACCEPTED_PREFIX + taskId);
        if (!matchesAcceptedDispatchReceipt(receipt, dispatchToken)) {
            return null;
        }
        int separator = receipt.lastIndexOf('|');
        if (separator < 0 || separator == receipt.length() - 1) {
            return null;
        }
        try {
            return Long.parseLong(receipt.substring(separator + 1));
        } catch (NumberFormatException e) {
            return null;
        }
    }

    private boolean matchesAcceptedDispatchReceipt(String receipt, String dispatchToken) {
        return Objects.equals(receipt, dispatchToken)
                || (receipt != null && dispatchToken != null && receipt.startsWith(dispatchToken + "|"));
    }

    private boolean finishAcceptedDispatchReceipt(QueuedTaskContext ctx, String member) {
        if (!hasAcceptedDispatchReceipt(ctx.getTaskId(), ctx.getDispatchToken())) {
            return false;
        }
        try {
            stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
            extractBillingService.confirmResumeBillingSubmission(ctx.getTaskId(), ctx.getDispatchToken());
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.34", ctx.getTaskId()), e);
        }
        return true;
    }

    private void failEnqueue(QueuedTaskContext ctx) {
        if (ctx == null || ctx.getTaskId() == null) {
            return;
        }
        Long taskId = ctx.getTaskId();
        RLock lock = acquireDispatchLock(taskId);
        if (lock == null) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.35", taskId));
            return;
        }
        try {
            failEnqueueLockHeld(ctx);
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    private void failEnqueueLockHeld(QueuedTaskContext ctx) {
        Long taskId = ctx.getTaskId();
        if (StrUtil.isBlank(ctx.getDispatchToken())) {
            RightHandExtractTask current = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(RightHandExtractTask::getId, RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current != null) {
                ctx.setDispatchToken(current.getBillingTraceId());
            }
        }
        if (StrUtil.isBlank(ctx.getDispatchToken())) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.36", taskId));
            return;
        }
        if (tryRollbackResumableVideoTask(taskId, ctx.getDispatchToken(), "入队失败")) {
            return;
        }
        int rows;
        try {
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.in(RightHandExtractTask::getStatus, STATUS_PENDING, STATUS_QUEUED);
            upd.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
            upd.set(RightHandExtractTask::getStatus, "FAILED");
            upd.set(RightHandExtractTask::getErrorMessage, "入队失败")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(
                                    Messages.get("error.application_core.rps.queue.task_queue_service.6")));
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            rows = extractTaskService.getBaseMapper().update(null, upd);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.37", taskId), e);
            return;
        }
        if (rows == 0) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.38", taskId));
            return;
        }
        releaseSlotsLockHeld(taskId, ctx.getDispatchToken());
        try {
            sseManager.sendError(taskId, Messages.get("error.application_core.rps.queue.task_queue_service.6"));
        } catch (Exception ignore) {
        }
        if (taskFinalizer != null) {
            try {
                taskFinalizer.onQueueTaskTerminated(taskId, ctx.getDispatchToken());
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.39", taskId), e);
            }
        }
    }

    private double computeScore(long enqueueMillis, int priority) {
        return (double) (enqueueMillis - (long) priority * PRIORITY_WEIGHT);
    }

    private RLock acquireDispatchLock(Long taskId) {
        RLock lock = redissonClient.getLock(TaskQueueKeys.dispatchLockKey(taskId));
        try {
            return lock.tryLock() ? lock : null;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.40", taskId), e);
            return null;
        }
    }

    private RLock acquireMqConsumerDispatchLock(Long taskId) {
        RLock lock = redissonClient.getLock(TaskQueueKeys.dispatchLockKey(taskId));
        try {
            return lock.tryLock(MQ_CONSUMER_DISPATCH_LOCK_WAIT_SECONDS, TimeUnit.SECONDS) ? lock : null;
        } catch (InterruptedException e) {
            Thread.currentThread().interrupt();
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.41", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.rps.queue.task_queue_service.42",
                    taskId,
                    e.getClass().getSimpleName()));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }
    }

    private void releaseDispatchLock(Long taskId, RLock lock) {
        if (lock == null) {
            return;
        }
        try {
            if (lock.isHeldByCurrentThread()) {
                lock.unlock();
            }
        } catch (Exception e) {
            log.debug(Messages.get("log.application_core.rps.queue.task_queue_service.43", taskId, e.getMessage()));
        }
    }

    public void assertTaskDispatchLockHeld(Long taskId) {
        RLock lock = redissonClient.getLock(TaskQueueKeys.dispatchLockKey(taskId));
        if (!lock.isHeldByCurrentThread()) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.44", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }
    }

    public <T> T executeWithTaskDispatchLock(Long taskId, Supplier<T> action) {
        if (taskId == null || action == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.queue.batch_parent_submission_guard.1"));
        }
        RLock lock = null;
        for (int i = 0; i < CANCEL_LOCK_TRY_TIMES && lock == null; i++) {
            lock = acquireDispatchLock(taskId);
            if (lock == null) {
                try {
                    Thread.sleep(CANCEL_LOCK_TRY_INTERVAL_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    break;
                }
            }
        }
        if (lock == null) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.45", taskId));
            throw new ServiceException(
                    Messages.get("error.application_core.billing.service.impl.account_update_service_impl.1"));
        }

        try {
            T result = action.get();
            assertTaskDispatchLockHeld(taskId);
            return result;
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    public synchronized void dispatchTick() {
        try {
            reconcileStaleResumeBillings();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.46"), e);
        }
        try {
            reconcileTerminalSlots();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.47"), e);
        }
        try {
            reapDeadOwnerLocalTasks();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.48"), e);
        }
        try {
            drain();
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.49"), e);
        }
    }

    private void reapDeadOwnerLocalTasks() {
        Set<String> waiting = stringRedisTemplate.opsForZSet().range(TaskQueueKeys.WAIT_ZSET, 0, MAX_DRAIN_SCAN - 1);
        if (CollectionUtil.isEmpty(waiting)) {
            return;
        }
        Map<String, Boolean> aliveCache = new HashMap<>();
        for (String member : waiting) {
            Long taskId;
            try {
                taskId = Long.parseLong(member);
            } catch (NumberFormatException e) {
                continue;
            }

            QueuedTaskContext ctx = loadCtx(taskId);
            if (ctx == null
                    || !LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())
                    || StrUtil.isBlank(ctx.getOwnerInstanceId())) {
                continue;
            }
            String owner = ctx.getOwnerInstanceId();
            if (aliveCache.computeIfAbsent(owner, leaseManager::isInstanceAlive)) {
                continue;
            }
            RLock dispatchLockToken = acquireDispatchLock(taskId);
            if (dispatchLockToken == null) {
                continue;
            }
            try {
                if (leaseManager.isInstanceAlive(owner)) {
                    continue;
                }
                RightHandExtractTask task = extractTaskService
                        .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                                .select(RightHandExtractTask::getId, RightHandExtractTask::getStatus)
                                .eq(RightHandExtractTask::getId, taskId)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                if (task == null || !STATUS_QUEUED.equals(task.getStatus())) {
                    continue;
                }
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.50", taskId, owner));
                failTaskAndRefund(ctx, Messages.get("error.application_core.rps.queue.task_queue_service.7"));
            } finally {
                releaseDispatchLock(taskId, dispatchLockToken);
            }
        }
    }

    private void reconcileTerminalSlots() {
        Set<String> occupants = slotManager.getGlobalOccupants();
        if (CollectionUtil.isEmpty(occupants)) {
            return;
        }
        for (String s : occupants) {
            Long taskId;
            try {
                taskId = Long.parseLong(s);
            } catch (NumberFormatException ignore) {
                continue;
            }

            RLock lock = acquireDispatchLock(taskId);
            if (lock == null) {
                continue;
            }
            try {
                RightHandExtractTask current = extractTaskService
                        .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                                .select(
                                        RightHandExtractTask::getId,
                                        RightHandExtractTask::getStatus,
                                        RightHandExtractTask::getUserId,
                                        RightHandExtractTask::getBillingTraceId)
                                .eq(RightHandExtractTask::getId, taskId)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                String status = current == null ? null : current.getStatus();
                if (status == null || TERMINAL_STATUS.contains(status)) {
                    QueuedTaskContext terminalCtx = current == null ? loadCtx(taskId) : null;
                    releaseSlotsLockHeld(
                            taskId,
                            current != null
                                    ? current.getBillingTraceId()
                                    : (terminalCtx == null ? null : terminalCtx.getDispatchToken()));
                    continue;
                }
                if (leaseManager.isAlive(taskId)) {
                    slotManager.renewOccupancy(taskId, current.getUserId());
                }
            } finally {
                releaseDispatchLock(taskId, lock);
            }
        }
    }

    private void drain() {
        int globalLimit = concurrencyConfig.getGlobalLimit();
        Set<String> waiting = stringRedisTemplate.opsForZSet().range(TaskQueueKeys.WAIT_ZSET, 0, MAX_DRAIN_SCAN - 1);
        if (CollectionUtil.isEmpty(waiting)) {
            return;
        }

        for (String member : waiting) {
            if (slotManager.getGlobalOccupied() >= globalLimit) {
                break;
            }
            Long taskId;
            try {
                taskId = Long.parseLong(member);
            } catch (NumberFormatException e) {
                continue;
            }

            RLock dispatchLockToken = acquireDispatchLock(taskId);
            if (dispatchLockToken == null) {
                continue;
            }
            try {
                QueuedTaskContext ctx = loadCtx(taskId);
                if (ctx == null) {
                    ctx = rebuildCtxFromDb(taskId);
                    if (ctx == null) {
                        stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
                        continue;
                    }
                }

                RightHandExtractTask task = extractTaskService
                        .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                                .select(
                                        RightHandExtractTask::getId,
                                        RightHandExtractTask::getStatus,
                                        RightHandExtractTask::getBillingTraceId)
                                .eq(RightHandExtractTask::getId, taskId)
                                .last("LIMIT 1"))
                        .stream()
                        .findFirst()
                        .orElse(null);
                String status = (task == null) ? null : task.getStatus();
                if (task != null && !Objects.equals(ctx.getDispatchToken(), task.getBillingTraceId())) {
                    log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.51", taskId));
                    clearQueueReceiptLockHeld(taskId, ctx.getDispatchToken(), true);
                    continue;
                }
                if (!STATUS_QUEUED.equals(status) && !STATUS_PENDING.equals(status)) {
                    if (status == null || TERMINAL_STATUS.contains(status)) {
                        clearQueueReceiptLockHeld(taskId, ctx.getDispatchToken(), true);
                    } else {
                        stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
                    }
                    continue;
                }

                if (isCancelRequested(taskId, ctx.getDispatchToken())) {
                    LambdaUpdateWrapper<RightHandExtractTask> cx = Wrappers.lambdaUpdate();
                    cx.eq(RightHandExtractTask::getId, taskId);
                    cx.eq(RightHandExtractTask::getStatus, status);
                    cx.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
                    cx.set(RightHandExtractTask::getStatus, "CANCELLED");
                    cx.set(RightHandExtractTask::getErrorMessage, "用户取消")
                            .set(
                                    RightHandExtractTask::getErrorDetailJson,
                                    TaskErrorSnapshot.fromMessage(
                                            Messages.get(
                                                    "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
                    cx.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
                    int cxRows = extractTaskService.getBaseMapper().update(null, cx);
                    if (cxRows > 0) {
                        releaseSlotsLockHeld(taskId, ctx.getDispatchToken());
                        try {
                            if (ctx.getUserId() != null) {
                                extractBillingService.refundBilling(taskId, ctx.getUserId(), ctx.getDispatchToken());
                            }
                        } catch (Exception e) {
                            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.52", taskId), e);
                        }
                        try {
                            sseManager.sendCancelled(
                                    taskId,
                                    Messages.get(
                                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6"));
                        } catch (Exception ignore) {
                        }
                        if (taskFinalizer != null) {
                            try {
                                taskFinalizer.onQueueTaskTerminated(taskId, ctx.getDispatchToken());
                            } catch (Exception e) {
                                log.warn(
                                        Messages.get("log.application_core.rps.queue.task_queue_service.53", taskId),
                                        e);
                            }
                        }
                        log.info(Messages.get("log.application_core.rps.queue.task_queue_service.54", taskId));
                    }
                    clearCancelRequested(taskId, ctx.getDispatchToken());
                    continue;
                }

                if (STATUS_PENDING.equals(status)) {
                    boolean recovered = redispatchPending(ctx, member, null);
                    if (!recovered && LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())) {
                        String owner = ctx.getOwnerInstanceId();
                        boolean ownerDead = StrUtil.isBlank(owner) || !leaseManager.isInstanceAlive(owner);
                        boolean localJobLost = Objects.equals(owner, leaseManager.getInstanceId())
                                && !localJobRegistry.contains(taskId, ctx.getDispatchToken());
                        boolean acceptedOrRunning = hasAcceptedDispatchReceipt(taskId, ctx.getDispatchToken())
                                || leaseManager.isAlive(taskId);
                        if (ownerDead || (localJobLost && !acceptedOrRunning)) {
                            failTaskAndRefund(
                                    ctx, Messages.get("error.application_core.rps.queue.task_queue_service.8"));
                        }
                    }
                    continue;
                }

                if (LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())
                        && StrUtil.isNotBlank(ctx.getOwnerInstanceId())
                        && !ctx.getOwnerInstanceId().equals(leaseManager.getInstanceId())) {
                    continue;
                }

                int userLimit = concurrencyConfig.getUserLimit(ctx.getUserId());

                TaskDispatchExecutor execProbe = executors().get(ctx.getDispatchMode());
                if (execProbe != null && execProbe.saturated()) {
                    continue;
                }

                Long acq = slotManager.tryAcquire(taskId, ctx.getUserId(), globalLimit, userLimit);
                if (acq == null) {
                    break;
                }
                if (acq == 1L) {
                    boolean ok = admitAndDispatch(ctx, member);
                    if (!ok) {
                        log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.55", taskId));
                    }
                } else if (acq == -1L) {
                    break;
                }
            } finally {
                releaseDispatchLock(taskId, dispatchLockToken);
            }
        }

        refreshQueuePositions();
    }

    private boolean admitAndDispatch(QueuedTaskContext ctx, String member) {
        Long taskId = ctx.getTaskId();
        LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
        upd.eq(RightHandExtractTask::getId, taskId);
        upd.eq(RightHandExtractTask::getStatus, STATUS_QUEUED);
        upd.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
        upd.set(RightHandExtractTask::getStatus, STATUS_PENDING);
        upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
        int rows = extractTaskService.getBaseMapper().update(null, upd);
        if (rows == 0) {
            try {
                slotManager.release(taskId, ctx.getUserId());
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.56", taskId), e);
            }
            try {
                stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.57", taskId), e);
            }
            return false;
        }

        if (LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())) {
            leaseManager.markActive(taskId);
        } else {
            leaseManager.renew(taskId);
        }

        TaskDispatchExecutor exec = executors().get(ctx.getDispatchMode());
        if (exec == null) {
            log.error(Messages.get(
                    "log.application_core.rps.queue.task_queue_service.58", ctx.getDispatchMode(), taskId));
            rollbackDispatchFailure(ctx);
            return false;
        }

        if (exec.saturated()) {
            log.warn(Messages.get(
                    "log.application_core.rps.queue.task_queue_service.59", taskId, ctx.getDispatchMode()));
            requeueAfterRetryableReject(ctx, member);
            return false;
        }

        sseManager.sendAdmitted(taskId);

        try {
            boolean dispatched = exec.dispatch(ctx);
            if (!dispatched) {
                rollbackDispatchFailure(ctx);
                return false;
            }
            markDispatchAccepted(ctx);
            try {
                stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
                extractBillingService.confirmResumeBillingSubmission(taskId, ctx.getDispatchToken());
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.60", taskId), e);
            }
        } catch (TaskDispatchRetryableException retry) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.61", taskId, retry.getMessage()));
            requeueAfterRetryableReject(ctx, member);
            return false;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.62", taskId), e);
            rollbackDispatchFailure(ctx);
            return false;
        }

        log.info(Messages.get("log.application_core.rps.queue.task_queue_service.63", taskId, ctx.getDispatchMode()));
        return true;
    }

    private boolean redispatchPending(QueuedTaskContext ctx, String member, ResumeBillingContext resumeContext) {
        Long taskId = ctx.getTaskId();
        RightHandExtractTask current = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId,
                                RightHandExtractTask::getStatus,
                                RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (current == null
                || !STATUS_PENDING.equals(current.getStatus())
                || !Objects.equals(ctx.getDispatchToken(), current.getBillingTraceId())) {
            return false;
        }

        if (finishAcceptedDispatchReceipt(ctx, member)) {
            return true;
        }

        if (LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())) {
            if (StrUtil.isBlank(ctx.getOwnerInstanceId())
                    || !leaseManager.isInstanceAlive(ctx.getOwnerInstanceId())
                    || !Objects.equals(ctx.getOwnerInstanceId(), leaseManager.getInstanceId())
                    || !localJobRegistry.contains(taskId, ctx.getDispatchToken())) {
                return false;
            }
        }

        Long acquired = slotManager.tryAcquire(
                taskId,
                ctx.getUserId(),
                concurrencyConfig.getGlobalLimit(),
                concurrencyConfig.getUserLimit(ctx.getUserId()));
        if (!Objects.equals(acquired, 1L)) {
            return false;
        }
        if (LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())) {
            leaseManager.markActive(taskId);
        } else {
            leaseManager.renew(taskId);
        }

        TaskDispatchExecutor executor = executors().get(ctx.getDispatchMode());
        if (executor == null || executor.saturated()) {
            slotManager.release(taskId, ctx.getUserId());
            leaseManager.release(taskId);
            return false;
        }
        try {
            if (!executor.dispatch(ctx)) {
                slotManager.release(taskId, ctx.getUserId());
                leaseManager.release(taskId);
                return false;
            }
            markDispatchAccepted(ctx);
            try {
                stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
                extractBillingService.confirmResumeBillingSubmission(taskId, ctx.getDispatchToken());
            } catch (Exception receiptEx) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.64", taskId), receiptEx);
            }
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.65", taskId));
            return true;
        } catch (TaskDispatchRetryableException e) {
            slotManager.release(taskId, ctx.getUserId());
            leaseManager.release(taskId);
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.66", taskId));
            return false;
        } catch (Exception e) {
            slotManager.release(taskId, ctx.getUserId());
            leaseManager.release(taskId);
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.67", taskId), e);
            return false;
        }
    }

    private void rollbackDispatchFailure(QueuedTaskContext ctx) {
        failTaskAndRefund(ctx, Messages.get("error.application_core.rps.queue.task_queue_service.9"));
    }

    private void failTaskAndRefund(QueuedTaskContext ctx, String errorMessage) {
        Long taskId = ctx.getTaskId();
        if (StrUtil.isBlank(ctx.getDispatchToken())) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.68", taskId));
            return;
        }
        if (StrUtil.isNotBlank(ctx.getDispatchToken())
                && extractBillingService.hasActiveResumeBilling(taskId, ctx.getDispatchToken())
                && extractBillingService.rollbackResumeAfterQueueFailure(taskId, ctx.getUserId())) {
            finishResumeRollbackResources(taskId, ctx.getDispatchToken());
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.69", taskId));
            return;
        }
        if (tryRollbackResumableVideoTask(taskId, ctx.getDispatchToken(), errorMessage)) {
            return;
        }
        int rows;
        try {
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.in(RightHandExtractTask::getStatus, STATUS_PENDING, STATUS_QUEUED);
            upd.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
            upd.set(RightHandExtractTask::getStatus, "FAILED");
            upd.set(RightHandExtractTask::getErrorMessage, errorMessage)
                    .set(RightHandExtractTask::getErrorDetailJson, TaskErrorSnapshot.fromMessage(errorMessage));
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            rows = extractTaskService.getBaseMapper().update(null, upd);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.70", taskId), e);
            return;
        }
        if (rows == 0) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.71", taskId));
            return;
        }
        try {
            if (ctx.getUserId() != null) {
                extractBillingService.refundBilling(taskId, ctx.getUserId(), ctx.getDispatchToken());
            }
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.72", taskId), e);
        }
        releaseSlots(taskId, ctx.getDispatchToken());
        try {
            sseManager.sendError(taskId, errorMessage);
        } catch (Exception ignore) {
        }
        if (taskFinalizer != null) {
            try {
                taskFinalizer.onQueueTaskTerminated(taskId, ctx.getDispatchToken());
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.73", taskId), e);
            }
        }
    }

    private static final String TASK_TYPE_STORYBOARD_VIDEO_GENERATE = "storyboard_video_generate";

    private static final String TASK_TYPE_STORYBOARD_IMAGE_GENERATE = "storyboard_image_generate";

    private boolean tryRollbackResumableVideoTask(Long taskId, String dispatchToken, String errorMessage) {
        try {
            RightHandExtractTask t = extractTaskService.getById(taskId);
            if (t == null
                    || !Objects.equals(dispatchToken, t.getBillingTraceId())
                    || (!TASK_TYPE_STORYBOARD_VIDEO_GENERATE.equals(t.getTaskType())
                            && !TASK_TYPE_STORYBOARD_IMAGE_GENERATE.equals(t.getTaskType()))) {
                return false;
            }
            int runNo = 0;
            Integer priorTotalCount = null;
            try {
                com.fasterxml.jackson.databind.JsonNode node =
                        OBJECT_MAPPER.readTree(t.getInputSnapshot() == null ? "{}" : t.getInputSnapshot());
                runNo = node.path("runNo").asInt(0);
                if (node.hasNonNull("priorTotalCount")) {
                    priorTotalCount = node.get("priorTotalCount").asInt();
                }
            } catch (Exception ignore) {
            }
            if (runNo <= 0) {
                return false;
            }
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.in(RightHandExtractTask::getStatus, STATUS_PENDING, STATUS_QUEUED);
            upd.eq(RightHandExtractTask::getBillingTraceId, dispatchToken);
            upd.set(RightHandExtractTask::getStatus, "PARTIAL_FAILED");
            if (priorTotalCount != null) {
                upd.set(RightHandExtractTask::getTotalCount, priorTotalCount);
            }
            upd.set(RightHandExtractTask::getErrorMessage, "续生提交失败，可重试")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(
                                    Messages.get("error.application_core.rps.queue.task_queue_service.10")));
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            int rows = extractTaskService.getBaseMapper().update(null, upd);
            if (rows == 0) {
                return false;
            }
            releaseSlots(taskId, dispatchToken);
            if (taskFinalizer != null) {
                try {
                    taskFinalizer.onQueueTaskTerminated(taskId, dispatchToken);
                } catch (Exception e) {
                    log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.74", taskId), e);
                }
            }
            try {
                Object data = null;
                String rd = t.getResultData();
                if (rd != null && !rd.isEmpty()) {
                    try {
                        data = OBJECT_MAPPER.readValue(rd, Object.class);
                    } catch (Exception ignore) {
                        data = null;
                    }
                }
                sseManager.sendPartialFailed(
                        taskId, data, Messages.get("error.application_core.rps.queue.task_queue_service.10"));
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.75", taskId), e);
            }
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.76", taskId, errorMessage));
            return true;
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.77", taskId), e);
            return false;
        }
    }

    private void requeueAfterRetryableReject(QueuedTaskContext ctx, String member) {
        Long taskId = ctx.getTaskId();
        slotManager.release(taskId, ctx.getUserId());
        leaseManager.release(taskId);

        long enqueueMillis = ctx.getEnqueueMillis() != null ? ctx.getEnqueueMillis() : System.currentTimeMillis();
        try {
            stringRedisTemplate.opsForZSet().add(TaskQueueKeys.WAIT_ZSET, member, computeScore(enqueueMillis, 0));
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.78", taskId), e);
            rollbackDispatchFailure(ctx);
            return;
        }

        int rows;
        try {
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.eq(RightHandExtractTask::getStatus, STATUS_PENDING);
            upd.eq(RightHandExtractTask::getBillingTraceId, ctx.getDispatchToken());
            upd.set(RightHandExtractTask::getStatus, STATUS_QUEUED);
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            rows = extractTaskService.getBaseMapper().update(null, upd);
        } catch (Exception e) {
            log.error(Messages.get("log.application_core.rps.queue.task_queue_service.79", taskId), e);
            try {
                stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, member);
            } catch (Exception ignore) {
            }
            rollbackDispatchFailure(ctx);
            return;
        }
        if (rows == 0) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.80", taskId));
            clearQueueReceiptLockHeld(taskId, ctx.getDispatchToken(), false);
            return;
        }

        try {
            pushQueuedEventLockHeld(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.81", taskId), e);
        }
    }

    public void releaseSlots(Long taskId, String dispatchToken) {
        if (taskId == null || StrUtil.isBlank(dispatchToken)) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.82", taskId));
            return;
        }
        RLock lock = null;
        for (int i = 0; i < CANCEL_LOCK_TRY_TIMES && lock == null; i++) {
            lock = acquireDispatchLock(taskId);
            if (lock == null) {
                try {
                    Thread.sleep(CANCEL_LOCK_TRY_INTERVAL_MS);
                } catch (InterruptedException e) {
                    Thread.currentThread().interrupt();
                    return;
                }
            }
        }
        if (lock == null) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.83", taskId));
            return;
        }
        try {
            releaseSlotsLockHeld(taskId, dispatchToken);
        } finally {
            releaseDispatchLock(taskId, lock);
        }
    }

    private void releaseSlotsLockHeld(Long taskId, String dispatchToken) {
        QueuedTaskContext ctx = loadCtx(taskId);
        RightHandExtractTask task = null;
        try {
            task = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId, RightHandExtractTask::getUserId,
                                    RightHandExtractTask::getStatus, RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.84", taskId), e);
            return;
        }

        if (task != null && !TERMINAL_STATUS.contains(task.getStatus())) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.85", taskId, task.getStatus()));
            return;
        }

        String dbToken = task == null ? null : task.getBillingTraceId();
        String ctxToken = ctx == null ? null : ctx.getDispatchToken();
        String expectedToken = dispatchToken;
        if (StrUtil.isBlank(expectedToken)) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.86", taskId));
            return;
        }
        boolean dbMatches = expectedToken != null && Objects.equals(expectedToken, dbToken);
        boolean ctxMatches = expectedToken != null && Objects.equals(expectedToken, ctxToken);
        if (expectedToken != null && ctx != null && !ctxMatches) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.87", taskId));
            return;
        }
        if (expectedToken != null && !dbMatches && !ctxMatches) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.88", taskId));
            return;
        }

        Long userId = ctx != null && (expectedToken == null || Objects.equals(expectedToken, ctxToken))
                ? ctx.getUserId()
                : (task == null ? null : task.getUserId());
        try {
            slotManager.release(taskId, userId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.89", taskId), e);
        }
        try {
            leaseManager.release(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.90", taskId), e);
        }
        clearQueueReceiptLockHeld(taskId, expectedToken, true);
        try {
            stringRedisTemplate.delete(LEGACY_MQ_RECEIPT_PREFIX + taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.91", taskId), e);
        }
        try {
            stringRedisTemplate.delete(DISPATCH_ACCEPTED_PREFIX + taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.92", taskId), e);
        }
        try {
            wakeup();
        } catch (Exception ignore) {
        }
    }

    private boolean clearQueueReceiptLockHeld(Long taskId, String dispatchToken, boolean removeLocalJob) {
        if (taskId == null || StrUtil.isBlank(dispatchToken)) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.93", taskId));
            return false;
        }
        QueuedTaskContext current = loadCtx(taskId);
        if (current != null && !Objects.equals(dispatchToken, current.getDispatchToken())) {
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.94", taskId));
            return false;
        }
        try {
            stringRedisTemplate.opsForZSet().remove(TaskQueueKeys.WAIT_ZSET, String.valueOf(taskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.95", taskId), e);
        }
        try {
            stringRedisTemplate.delete(TaskQueueKeys.ctxKey(taskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.96", taskId), e);
        }
        if (removeLocalJob) {
            try {
                localJobRegistry.remove(taskId, dispatchToken);
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.97", taskId), e);
            }
        }
        return true;
    }

    private static final int CANCEL_LOCK_TRY_TIMES = 5;
    private static final long CANCEL_LOCK_TRY_INTERVAL_MS = 20L;

    public boolean tryCancelQueuedOrPending(Long taskId) {
        if (taskId == null) {
            return false;
        }
        RLock dispatchLockToken = null;
        for (int i = 0; i < CANCEL_LOCK_TRY_TIMES; i++) {
            dispatchLockToken = acquireDispatchLock(taskId);
            if (dispatchLockToken != null) {
                break;
            }
            try {
                Thread.sleep(CANCEL_LOCK_TRY_INTERVAL_MS);
            } catch (InterruptedException ie) {
                Thread.currentThread().interrupt();
                break;
            }
        }
        if (dispatchLockToken == null) {
            markCancelRequested(taskId);
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.98", taskId));
            return false;
        }
        try {
            RightHandExtractTask current = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId,
                                    RightHandExtractTask::getStatus,
                                    RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current == null
                    || (!STATUS_PENDING.equals(current.getStatus()) && !STATUS_QUEUED.equals(current.getStatus()))
                    || StrUtil.isBlank(current.getBillingTraceId())) {
                return false;
            }
            String expectedTraceId = current.getBillingTraceId();
            LambdaUpdateWrapper<RightHandExtractTask> upd = Wrappers.lambdaUpdate();
            upd.eq(RightHandExtractTask::getId, taskId);
            upd.in(RightHandExtractTask::getStatus, STATUS_PENDING, STATUS_QUEUED);
            upd.eq(RightHandExtractTask::getBillingTraceId, expectedTraceId);
            upd.set(RightHandExtractTask::getStatus, "CANCELLED");
            upd.set(RightHandExtractTask::getErrorMessage, "用户取消")
                    .set(
                            RightHandExtractTask::getErrorDetailJson,
                            TaskErrorSnapshot.fromMessage(
                                    Messages.get(
                                            "error.application_core.storyboard.service.impl.storyboard_audio_batch_service_impl.6")));
            upd.set(RightHandExtractTask::getUpdateTime, DateUtils.getNowDate());
            int rows = extractTaskService.getBaseMapper().update(null, upd);
            if (rows == 0) {
                return false;
            }
            releaseSlotsLockHeld(taskId, expectedTraceId);
            clearCancelRequested(taskId, expectedTraceId);
            log.info(Messages.get("log.application_core.rps.queue.task_queue_service.99", taskId));
            return true;
        } finally {
            releaseDispatchLock(taskId, dispatchLockToken);
        }
    }

    private void reconcileStaleResumeBillings() {
        List<ResumeBillingRecovery> recoveries = extractBillingService.listStaleResumeBillingRecoveries(100);
        for (ResumeBillingRecovery recovery : recoveries) {
            Long taskId = recovery.taskId();
            RLock lock = acquireDispatchLock(taskId);
            if (lock == null) {
                continue;
            }
            try {
                ResumeBillingContext context = recovery.context();
                if (!extractBillingService.hasActiveResumeBilling(taskId, context.resumeTraceId())) {
                    continue;
                }
                String state = context.rollbackState();
                if (RESUME_STATE_DISPATCH_INTENT.equals(state)) {
                    reconcileResumeDispatchIntent(recovery);
                } else if (RESUME_STATE_PREPARED.equals(state)
                        || RESUME_STATE_FUNDS_FROZEN.equals(state)
                        || RESUME_STATE_ROLLBACK_REQUIRED.equals(state)) {
                    extractBillingService.recoverResumeBillingIfNeeded(taskId, recovery.userId());
                    if (!extractBillingService.hasActiveResumeBilling(taskId, context.resumeTraceId())) {
                        finishResumeRollbackResources(taskId, context.resumeTraceId());
                    }
                }
            } catch (Exception e) {
                log.error(Messages.get("log.application_core.rps.queue.task_queue_service.100", taskId), e);
            } finally {
                releaseDispatchLock(taskId, lock);
            }
        }
    }

    private void reconcileResumeDispatchIntent(ResumeBillingRecovery recovery) {
        ResumeBillingContext context = recovery.context();
        Long taskId = recovery.taskId();
        RightHandExtractTask task = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(
                                RightHandExtractTask::getId, RightHandExtractTask::getProjectId,
                                RightHandExtractTask::getEpisodeId, RightHandExtractTask::getUserId,
                                RightHandExtractTask::getModelCode, RightHandExtractTask::getTaskType,
                                RightHandExtractTask::getStatus, RightHandExtractTask::getBillingTraceId)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (task == null || !Objects.equals(context.resumeTraceId(), task.getBillingTraceId())) {
            return;
        }

        String status = task.getStatus();
        if (!STATUS_PENDING.equals(status) && !STATUS_QUEUED.equals(status)) {
            boolean workerClaimed = STATUS_PROCESSING.equals(status)
                    || STATUS_FINALIZING.equals(status)
                    || "SUCCEEDED".equals(status)
                    || "PARTIAL_FAILED".equals(status);
            if (workerClaimed || hasAcceptedDispatchReceipt(taskId, context.resumeTraceId())) {
                extractBillingService.confirmResumeBillingSubmission(taskId, context);
            } else if ("FAILED".equals(status) || "CANCELLED".equals(status)) {
                rollbackUnrecoverableResumeDispatch(recovery);
            }
            return;
        }

        QueuedTaskContext queuedContext = loadCtx(taskId);
        boolean contextMatches = matchesResumeQueueContext(queuedContext, task, context);
        if (!contextMatches) {
            boolean localMode = LocalTaskDispatchExecutor.MODE.equals(context.dispatchMode());
            if (localMode) {
                rollbackUnrecoverableResumeDispatch(recovery);
                return;
            }
            queuedContext = buildResumeQueueContext(task, context);
        }

        boolean waiting;
        try {
            waiting = stringRedisTemplate.opsForZSet().score(TaskQueueKeys.WAIT_ZSET, String.valueOf(taskId)) != null;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.101", taskId), e);
            return;
        }

        if (STATUS_QUEUED.equals(status)) {
            if (!validateLocalRecoveryOwner(queuedContext, false, recovery)) {
                return;
            }
            try {
                long enqueueMillis = queuedContext.getEnqueueMillis() == null
                        ? resolveResumeEnqueueMillis(context)
                        : queuedContext.getEnqueueMillis();
                queuedContext.setEnqueueMillis(enqueueMillis);
                writeQueueReceipt(queuedContext, computeScore(enqueueMillis, 0));
                wakeup();
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.102", taskId), e);
            }
            return;
        }

        if (waiting) {
            if (!validateLocalRecoveryOwner(queuedContext, true, recovery)) {
                return;
            }
            if (!redispatchPending(queuedContext, String.valueOf(taskId), context)
                    && LocalTaskDispatchExecutor.MODE.equals(queuedContext.getDispatchMode())) {
                rollbackUnrecoverableResumeDispatch(recovery);
            }
            return;
        }

        if (!contextMatches) {
            try {
                long enqueueMillis = queuedContext.getEnqueueMillis() == null
                        ? resolveResumeEnqueueMillis(context)
                        : queuedContext.getEnqueueMillis();
                queuedContext.setEnqueueMillis(enqueueMillis);
                writeQueueReceipt(queuedContext, computeScore(enqueueMillis, 0));
                redispatchPending(queuedContext, String.valueOf(taskId), context);
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.103", taskId), e);
            }
            return;
        }

        if (LocalTaskDispatchExecutor.MODE.equals(queuedContext.getDispatchMode())) {
            String owner = queuedContext.getOwnerInstanceId();
            if (StrUtil.isBlank(owner) || !leaseManager.isInstanceAlive(owner)) {
                rollbackUnrecoverableResumeDispatch(recovery);
                return;
            }
            if (Objects.equals(owner, leaseManager.getInstanceId())
                    && localJobRegistry.contains(taskId, queuedContext.getDispatchToken())) {
                try {
                    writeQueueReceipt(
                            queuedContext,
                            computeScore(
                                    queuedContext.getEnqueueMillis() == null
                                            ? resolveResumeEnqueueMillis(context)
                                            : queuedContext.getEnqueueMillis(),
                                    0));
                    if (!redispatchPending(queuedContext, String.valueOf(taskId), context)) {
                        rollbackUnrecoverableResumeDispatch(recovery);
                    }
                } catch (Exception e) {
                    log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.104", taskId), e);
                }
                return;
            }
            if (!leaseManager.isAlive(taskId)) {
                rollbackUnrecoverableResumeDispatch(recovery);
                return;
            }
        }

        extractBillingService.confirmResumeBillingSubmission(taskId, context);
    }

    private boolean matchesResumeQueueContext(
            QueuedTaskContext queuedContext, RightHandExtractTask task, ResumeBillingContext context) {
        return queuedContext != null
                && Objects.equals(task.getId(), queuedContext.getTaskId())
                && Objects.equals(task.getProjectId(), queuedContext.getProjectId())
                && Objects.equals(task.getEpisodeId(), queuedContext.getEpisodeId())
                && Objects.equals(task.getUserId(), queuedContext.getUserId())
                && Objects.equals(task.getModelCode(), queuedContext.getModelCode())
                && Objects.equals(task.getTaskType(), queuedContext.getTaskType())
                && Objects.equals(context.dispatchMode(), queuedContext.getDispatchMode())
                && Objects.equals(context.resumeTraceId(), queuedContext.getDispatchToken());
    }

    private boolean validateLocalRecoveryOwner(
            QueuedTaskContext ctx, boolean allowAcceptedReceipt, ResumeBillingRecovery recovery) {
        if (!LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())) {
            return true;
        }
        String owner = ctx.getOwnerInstanceId();
        if (StrUtil.isBlank(owner) || !leaseManager.isInstanceAlive(owner)) {
            rollbackUnrecoverableResumeDispatch(recovery);
            return false;
        }
        if (!Objects.equals(owner, leaseManager.getInstanceId())) {
            return false;
        }
        if (!localJobRegistry.contains(ctx.getTaskId(), ctx.getDispatchToken())) {
            if (allowAcceptedReceipt && hasAcceptedDispatchReceipt(ctx.getTaskId(), ctx.getDispatchToken())) {
                return true;
            }
            if (allowAcceptedReceipt && leaseManager.isAlive(ctx.getTaskId())) {
                return false;
            }
            rollbackUnrecoverableResumeDispatch(recovery);
            return false;
        }
        return true;
    }

    private QueuedTaskContext buildResumeQueueContext(RightHandExtractTask task, ResumeBillingContext context) {
        boolean localMode = LocalTaskDispatchExecutor.MODE.equals(context.dispatchMode());
        return QueuedTaskContext.builder()
                .taskId(task.getId())
                .projectId(task.getProjectId())
                .episodeId(task.getEpisodeId())
                .userId(task.getUserId())
                .modelCode(task.getModelCode())
                .taskType(task.getTaskType())
                .dispatchMode(localMode ? LocalTaskDispatchExecutor.MODE : MqTaskDispatchExecutor.MODE)
                .dispatchToken(context.resumeTraceId())
                .ownerInstanceId(localMode ? leaseManager.getInstanceId() : null)
                .enqueueMillis(resolveResumeEnqueueMillis(context))
                .build();
    }

    private long resolveResumeEnqueueMillis(ResumeBillingContext context) {
        return context.dispatchIntentMillis() == null ? System.currentTimeMillis() : context.dispatchIntentMillis();
    }

    private void rollbackUnrecoverableResumeDispatch(ResumeBillingRecovery recovery) {
        if (!extractBillingService.rollbackResumeAfterQueueFailure(recovery.taskId(), recovery.userId())) {
            return;
        }
        finishResumeRollbackResources(recovery.taskId(), recovery.context().resumeTraceId());
    }

    private void finishResumeRollbackResources(Long taskId, String resumeTraceId) {
        releaseSlots(taskId, resumeTraceId);
        clearCancelRequested(taskId, resumeTraceId);
        if (taskFinalizer != null) {
            try {
                taskFinalizer.onQueueTaskTerminated(taskId, resumeTraceId);
            } catch (Exception e) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.105", taskId), e);
            }
        }
    }

    private void markCancelRequested(Long taskId) {
        try {
            RightHandExtractTask task = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(RightHandExtractTask::getId, RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            String dispatchToken = task == null ? null : task.getBillingTraceId();
            if (StrUtil.isBlank(dispatchToken)) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.106", taskId));
                return;
            }
            stringRedisTemplate
                    .opsForValue()
                    .set(TaskQueueKeys.cancelReqKey(taskId), dispatchToken, 30, TimeUnit.MINUTES);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.107", taskId), e);
        }
    }

    private boolean isCancelRequested(Long taskId, String dispatchToken) {
        try {
            String storedToken = stringRedisTemplate.opsForValue().get(TaskQueueKeys.cancelReqKey(taskId));
            return "1".equals(storedToken) || Objects.equals(dispatchToken, storedToken);
        } catch (Exception e) {
            return false;
        }
    }

    public void clearCancelRequested(Long taskId, String dispatchToken) {
        if (taskId == null || StrUtil.isBlank(dispatchToken)) {
            return;
        }
        try {
            stringRedisTemplate.execute(
                    new DefaultRedisScript<>(
                            "local v=redis.call('GET', KEYS[1]); "
                                    + "if v==ARGV[1] or v=='1' then return redis.call('DEL', KEYS[1]) end; return 0",
                            Long.class),
                    List.of(TaskQueueKeys.cancelReqKey(taskId)),
                    dispatchToken);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.108", taskId), e);
        }
    }

    public Integer getQueuePosition(Long taskId) {
        if (taskId == null) {
            return null;
        }
        Long rank = stringRedisTemplate.opsForZSet().rank(TaskQueueKeys.WAIT_ZSET, String.valueOf(taskId));
        return rank == null ? null : rank.intValue() + 1;
    }

    public long getQueueSize() {
        Long n = stringRedisTemplate.opsForZSet().zCard(TaskQueueKeys.WAIT_ZSET);
        return n == null ? 0L : n;
    }

    public void markProcessing(Long taskId) {
        leaseManager.markActive(taskId);
    }

    public void touchProcessing(Long taskId) {
        leaseManager.touchLease(taskId);
    }

    public void deactivateProcessingHeartbeat(Long taskId) {
        leaseManager.deactivateHeartbeat(taskId);
    }

    public boolean isLeaseAlive(Long taskId) {
        return leaseManager.isAlive(taskId);
    }

    public void clearLease(Long taskId, String expectedDispatchToken) {
        if (taskId == null || StrUtil.isBlank(expectedDispatchToken)) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.109", taskId));
            return;
        }
        executeWithTaskDispatchLock(taskId, () -> {
            RightHandExtractTask current = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId,
                                    RightHandExtractTask::getStatus,
                                    RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (current == null
                    || !Objects.equals(expectedDispatchToken, current.getBillingTraceId())
                    || !(STATUS_PROCESSING.equals(current.getStatus())
                            || STATUS_FINALIZING.equals(current.getStatus())
                            || STATUS_RECOVERING.equals(current.getStatus()))) {
                log.info(Messages.get("log.application_core.rps.queue.task_queue_service.110", taskId));
                return Boolean.FALSE;
            }
            leaseManager.release(taskId);
            return Boolean.TRUE;
        });
    }

    public long clearAllLeases() {
        try {
            Set<String> keys = stringRedisTemplate.keys(TaskQueueKeys.LEASE_PREFIX + "*");
            if (CollectionUtil.isEmpty(keys)) {
                return 0L;
            }
            Long n = stringRedisTemplate.delete(keys);
            return n == null ? 0L : n;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.111"), e);
            return 0L;
        }
    }

    private QueuedTaskContext loadCtx(Long taskId) {
        try {
            String json = stringRedisTemplate.opsForValue().get(TaskQueueKeys.ctxKey(taskId));
            if (StrUtil.isBlank(json)) {
                return null;
            }
            return OBJECT_MAPPER.readValue(json, QueuedTaskContext.class);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.112", taskId), e);
            return null;
        }
    }

    private QueuedTaskContext rebuildCtxFromDb(Long taskId) {
        try {
            RightHandExtractTask t = extractTaskService
                    .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                            .select(
                                    RightHandExtractTask::getId,
                                    RightHandExtractTask::getProjectId,
                                    RightHandExtractTask::getEpisodeId,
                                    RightHandExtractTask::getUserId,
                                    RightHandExtractTask::getModelCode,
                                    RightHandExtractTask::getTaskType,
                                    RightHandExtractTask::getBillingTraceId)
                            .eq(RightHandExtractTask::getId, taskId)
                            .last("LIMIT 1"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (t == null) {
                return null;
            }
            if (StrUtil.isBlank(t.getBillingTraceId())) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.113", taskId));
                return null;
            }
            String taskType = t.getTaskType();
            if (taskType == null || !MQ_CONSUMER_TASK_TYPES.contains(taskType)) {
                log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.114", taskId, taskType));
                return null;
            }
            QueuedTaskContext ctx = QueuedTaskContext.builder()
                    .taskId(t.getId())
                    .projectId(t.getProjectId())
                    .episodeId(t.getEpisodeId())
                    .userId(t.getUserId())
                    .modelCode(t.getModelCode())
                    .taskType(taskType)
                    .dispatchMode("MQ")
                    .dispatchToken(t.getBillingTraceId())
                    .enqueueMillis(System.currentTimeMillis())
                    .build();
            stringRedisTemplate.opsForValue().set(TaskQueueKeys.ctxKey(taskId), OBJECT_MAPPER.writeValueAsString(ctx));
            return ctx;
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.115", taskId), e);
            return null;
        }
    }

    private void pushQueuedEvent(Long taskId) {
        RLock dispatchLockToken = acquireDispatchLock(taskId);
        if (dispatchLockToken == null) {
            return;
        }
        try {
            sendQueuedIfStillQueued(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.116", taskId), e);
        } finally {
            releaseDispatchLock(taskId, dispatchLockToken);
        }
    }

    private void pushQueuedEventLockHeld(Long taskId) {
        try {
            sendQueuedIfStillQueued(taskId);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.117", taskId), e);
        }
    }

    private void sendQueuedIfStillQueued(Long taskId) {
        Integer position = getQueuePosition(taskId);
        if (position == null) {
            return;
        }
        RightHandExtractTask task = extractTaskService
                .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                        .select(RightHandExtractTask::getId, RightHandExtractTask::getStatus)
                        .eq(RightHandExtractTask::getId, taskId)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (task == null || !STATUS_QUEUED.equals(task.getStatus())) {
            return;
        }
        long total = getQueueSize();
        String blockedBy = computeBlockedBy(loadCtx(taskId));
        sseManager.sendQueued(taskId, position, position - 1, (int) total, blockedBy);
    }

    private void refreshQueuePositions() {
        try {
            Set<String> waiting =
                    stringRedisTemplate.opsForZSet().range(TaskQueueKeys.WAIT_ZSET, 0, MAX_DRAIN_SCAN - 1);
            if (CollectionUtil.isEmpty(waiting)) {
                return;
            }
            int total = (int) getQueueSize();
            boolean globalFull = slotManager.getGlobalOccupied() >= concurrencyConfig.getGlobalLimit();
            String selfInstanceId = leaseManager.getInstanceId();
            int idx = 0;
            for (String member : waiting) {
                idx++;
                Long taskId;
                try {
                    taskId = Long.parseLong(member);
                } catch (NumberFormatException e) {
                    continue;
                }
                QueuedTaskContext ctx = loadCtx(taskId);
                if (ctx != null
                        && LocalTaskDispatchExecutor.MODE.equals(ctx.getDispatchMode())
                        && StrUtil.isNotBlank(ctx.getOwnerInstanceId())
                        && !ctx.getOwnerInstanceId().equals(selfInstanceId)) {
                    continue;
                }
                RLock dispatchLockToken = acquireDispatchLock(taskId);
                if (dispatchLockToken == null) {
                    continue;
                }
                try {
                    Double score = stringRedisTemplate.opsForZSet().score(TaskQueueKeys.WAIT_ZSET, member);
                    if (score == null) {
                        continue;
                    }
                    RightHandExtractTask task = extractTaskService
                            .list(Wrappers.<RightHandExtractTask>lambdaQuery()
                                    .select(RightHandExtractTask::getId, RightHandExtractTask::getStatus)
                                    .eq(RightHandExtractTask::getId, taskId)
                                    .last("LIMIT 1"))
                            .stream()
                            .findFirst()
                            .orElse(null);
                    if (task == null || !STATUS_QUEUED.equals(task.getStatus())) {
                        continue;
                    }
                    String blockedBy = globalFull ? "GLOBAL_LIMIT" : computeBlockedBy(ctx);
                    sseManager.sendQueued(taskId, idx, idx - 1, total, blockedBy);
                } finally {
                    releaseDispatchLock(taskId, dispatchLockToken);
                }
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_queue_service.118"), e);
        }
    }

    private String computeBlockedBy(QueuedTaskContext ctx) {
        if (ctx == null) {
            return null;
        }
        if (slotManager.getGlobalOccupied() >= concurrencyConfig.getGlobalLimit()) {
            return "GLOBAL_LIMIT";
        }
        Long userId = ctx.getUserId();
        if (Objects.nonNull(userId) && slotManager.getUserOccupied(userId) >= concurrencyConfig.getUserLimit(userId)) {
            return "USER_LIMIT";
        }
        TaskDispatchExecutor exec = executors().get(ctx.getDispatchMode());
        if (exec != null && exec.saturated()) {
            return "LOCAL_EXECUTOR_LIMIT";
        }
        return null;
    }
}
