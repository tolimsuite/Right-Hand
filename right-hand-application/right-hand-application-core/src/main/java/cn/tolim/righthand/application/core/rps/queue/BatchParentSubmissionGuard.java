package cn.tolim.righthand.application.core.rps.queue;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.domain.RightHandExtractTask;
import cn.tolim.righthand.application.core.platform.service.IRightHandExtractTaskService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.Objects;
import java.util.concurrent.TimeUnit;
import java.util.function.Supplier;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.redisson.api.RLock;
import org.redisson.api.RedissonClient;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class BatchParentSubmissionGuard {
    private static final String LOCK_PREFIX = "batch:parent:submission:";
    private static final long WAIT_SECONDS = 10L;
    private static final ObjectMapper OBJECT_MAPPER = new ObjectMapper();
    private static final java.util.Set<String> ACTIVE_STATUSES =
            java.util.Set.of("PENDING", "QUEUED", "PROCESSING", "FINALIZING", "RECOVERING");

    private final RedissonClient redissonClient;
    private final IRightHandExtractTaskService extractTaskService;
    private final TaskCancelFlagManager taskCancelFlagManager;
    private final BatchTaskSlotService batchTaskSlotService;

    public <T> T execute(Long parentTaskId, Supplier<T> action) {
        if (parentTaskId == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.queue.batch_parent_submission_guard.1"));
        }
        return execute("parent:" + parentTaskId, action);
    }

    public <T> T execute(String scope, Supplier<T> action) {
        if (StrUtil.isBlank(scope) || action == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.queue.batch_parent_submission_guard.1"));
        }
        RLock lock;
        try {
            lock = redissonClient.getLock(LOCK_PREFIX + scope);
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.rps.queue.batch_parent_submission_guard.1", scope), ex);
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.26"));
        }
        boolean acquired;
        try {
            acquired = lock.tryLock(WAIT_SECONDS, TimeUnit.SECONDS);
        } catch (InterruptedException ex) {
            Thread.currentThread().interrupt();
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.26"));
        } catch (Exception ex) {
            log.error(Messages.get("log.application_core.rps.queue.batch_parent_submission_guard.2", scope), ex);
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.26"));
        }
        if (!acquired) {
            throw new ServiceException(
                    Messages.get("error.application_core.compose.service.impl.video_compose_service_impl.26"));
        }
        try {
            return action.get();
        } finally {
            try {
                if (lock.isHeldByCurrentThread()) {
                    lock.unlock();
                }
            } catch (Exception ex) {
                log.warn(Messages.get(
                        "log.application_core.rps.queue.batch_parent_submission_guard.3", scope, ex.getMessage()));
            }
        }
    }

    public <T> T executeManagedTask(Long parentTaskId, String expectedTraceId, Supplier<T> action) {
        return executeManagedTask(parentTaskId, expectedTraceId, action, BatchTaskExecutionRejectedException::new);
    }

    public <T> T executeManagedTask(
            Long parentTaskId,
            String expectedTraceId,
            Supplier<T> action,
            Supplier<? extends RuntimeException> rejectionFactory) {
        if (parentTaskId == null || action == null || rejectionFactory == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.queue.batch_parent_submission_guard.1"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(parentTaskId);
        if (Objects.isNull(task)) {
            throw rejectionFactory.get();
        }
        if (!batchTaskSlotService.isManagedBatchTask(task)) {
            return action.get();
        }
        return execute(parentTaskId, () -> {
            requireActiveExecutionCycle(parentTaskId, expectedTraceId, rejectionFactory);
            T result = action.get();
            requireActiveExecutionCycle(parentTaskId, expectedTraceId, rejectionFactory);
            return result;
        });
    }

    public <T> T executeManagedBusinessCommit(Long parentTaskId, String expectedTraceId, Supplier<T> action) {
        return executeManagedBusinessCommit(
                parentTaskId, expectedTraceId, action, BatchTaskExecutionRejectedException::new);
    }

    public <T> T executeManagedBusinessCommit(
            Long parentTaskId,
            String expectedTraceId,
            Supplier<T> action,
            Supplier<? extends RuntimeException> rejectionFactory) {
        if (parentTaskId == null || action == null || rejectionFactory == null) {
            throw new ServiceException(
                    Messages.get("error.application_core.rps.queue.batch_parent_submission_guard.1"));
        }
        RightHandExtractTask task = extractTaskService.selectRightHandExtractTaskById(parentTaskId);
        if (Objects.isNull(task)) {
            throw rejectionFactory.get();
        }
        if (!batchTaskSlotService.isManagedBatchTask(task)) {
            return action.get();
        }
        return execute(parentTaskId, () -> {
            requireBusinessCommitCycle(parentTaskId, expectedTraceId, rejectionFactory);
            return action.get();
        });
    }

    private void requireBusinessCommitCycle(
            Long parentTaskId, String expectedTraceId, Supplier<? extends RuntimeException> rejectionFactory) {
        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(parentTaskId);
        if (Objects.isNull(current)
                || !batchTaskSlotService.isManagedBatchTask(current)
                || !ACTIVE_STATUSES.contains(current.getStatus())
                || taskCancelFlagManager.isCancelled(parentTaskId)) {
            throw rejectionFactory.get();
        }
        if (StrUtil.isNotBlank(expectedTraceId)) {
            if (!Objects.equals(expectedTraceId, current.getBillingTraceId())) {
                throw rejectionFactory.get();
            }
            return;
        }
        if (StrUtil.isBlank(current.getBillingTraceId()) || !isConfirmedLegacySnapshot(current.getInputSnapshot())) {
            throw rejectionFactory.get();
        }
    }

    private boolean isConfirmedLegacySnapshot(String inputSnapshot) {
        if (StrUtil.isBlank(inputSnapshot)) {
            return false;
        }
        try {
            JsonNode snapshot = OBJECT_MAPPER.readTree(inputSnapshot);
            return snapshot.isObject() && !snapshot.has("logicalBatchSlots");
        } catch (Exception ex) {
            return false;
        }
    }

    private void requireActiveExecutionCycle(
            Long parentTaskId, String expectedTraceId, Supplier<? extends RuntimeException> rejectionFactory) {
        RightHandExtractTask current = extractTaskService.selectRightHandExtractTaskById(parentTaskId);
        if (Objects.isNull(current)
                || !batchTaskSlotService.isManagedBatchTask(current)
                || !ACTIVE_STATUSES.contains(current.getStatus())
                || !Objects.equals(expectedTraceId, current.getBillingTraceId())
                || taskCancelFlagManager.isCancelled(parentTaskId)) {
            throw rejectionFactory.get();
        }
    }
}
