package cn.tolim.righthand.application.core.rps.queue;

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
        log.info("任务执行实例ID初始化: {}", instanceId);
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
            log.debug("续实例存活心跳异常(忽略): {}", e.getMessage());
        }
        if (activeTaskIds.isEmpty()) {
            return;
        }
        for (Long taskId : activeTaskIds) {
            try {
                renew(taskId);
            } catch (Exception e) {
                log.debug("续租异常(忽略), taskId={}: {}", taskId, e.getMessage());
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
            log.warn("查询实例存活心跳失败, 视为存活, instanceId={}", instanceId, e);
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
            log.warn("写执行租约失败, taskId={}", taskId, e);
        }
    }

    public boolean isAlive(Long taskId) {
        if (taskId == null) {
            return false;
        }
        try {
            return Boolean.TRUE.equals(stringRedisTemplate.hasKey(TaskQueueKeys.leaseKey(taskId)));
        } catch (Exception e) {
            log.warn("查询执行租约失败, 视为存活, taskId={}", taskId, e);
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
            log.warn("释放执行租约失败, taskId={}", taskId, e);
        }
    }
}
