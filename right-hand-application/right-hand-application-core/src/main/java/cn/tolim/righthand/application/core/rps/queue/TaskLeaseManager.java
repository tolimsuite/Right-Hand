package cn.tolim.righthand.application.core.rps.queue;

import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.PostConstruct;
import java.lang.management.ManagementFactory;
import java.util.Set;
import java.util.UUID;
import java.util.concurrent.ConcurrentHashMap;
import java.util.concurrent.TimeUnit;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TaskLeaseManager {
    public static final long LEASE_TTL_SECONDS = 90L;

    public static final long INSTANCE_ALIVE_TTL_SECONDS = 90L;

    private final StringRedisTemplate stringRedisTemplate;

    private String instanceId;

    private final Set<Long> activeTaskIds = ConcurrentHashMap.newKeySet();

    @PostConstruct
    public void init() {
        String jvmName = ManagementFactory.getRuntimeMXBean().getName();
        this.instanceId = jvmName + "#" + UUID.randomUUID().toString().substring(0, 8);
        log.info(Messages.get("log.application_core.rps.queue.task_lease_manager.1", instanceId));
        renewInstanceAlive();
    }

    public String getInstanceId() {
        return instanceId;
    }

    public void markActive(Long taskId) {
        if (taskId == null) {
            return;
        }
        activeTaskIds.add(taskId);
        renew(taskId);
    }

    public void touchLease(Long taskId) {
        if (taskId == null) {
            return;
        }
        renew(taskId);
    }

    public void deactivateHeartbeat(Long taskId) {
        if (taskId == null) {
            return;
        }
        activeTaskIds.remove(taskId);
    }

    public void heartbeat() {
        try {
            renewInstanceAlive();
        } catch (Exception e) {
            log.debug(Messages.get("log.application_core.rps.queue.task_lease_manager.2", e.getMessage()));
        }
        if (activeTaskIds.isEmpty()) {
            return;
        }
        for (Long taskId : activeTaskIds) {
            try {
                renew(taskId);
            } catch (Exception e) {
                log.debug(Messages.get("log.application_core.rps.queue.task_lease_manager.3", taskId, e.getMessage()));
            }
        }
    }

    private void renewInstanceAlive() {
        stringRedisTemplate
                .opsForValue()
                .set(
                        TaskQueueKeys.instanceAliveKey(instanceId),
                        instanceId,
                        INSTANCE_ALIVE_TTL_SECONDS,
                        TimeUnit.SECONDS);
    }

    public boolean isInstanceAlive(String instanceId) {
        if (instanceId == null || instanceId.isEmpty()) {
            return true;
        }
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(TaskQueueKeys.instanceAliveKey(instanceId)));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_lease_manager.4", instanceId), e);
            return true;
        }
    }

    public void renew(Long taskId) {
        if (taskId == null) {
            return;
        }
        try {
            stringRedisTemplate
                    .opsForValue()
                    .set(TaskQueueKeys.leaseKey(taskId), instanceId, LEASE_TTL_SECONDS, TimeUnit.SECONDS);
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_lease_manager.5", taskId), e);
        }
    }

    public boolean isAlive(Long taskId) {
        if (taskId == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(TaskQueueKeys.leaseKey(taskId)));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_lease_manager.6", taskId), e);
            return true;
        }
    }

    public void release(Long taskId) {
        if (taskId == null) {
            return;
        }
        activeTaskIds.remove(taskId);
        try {
            stringRedisTemplate.delete(TaskQueueKeys.leaseKey(taskId));
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.rps.queue.task_lease_manager.7", taskId), e);
        }
    }
}
