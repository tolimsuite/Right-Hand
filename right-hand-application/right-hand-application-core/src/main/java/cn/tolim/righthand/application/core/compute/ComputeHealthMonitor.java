package cn.tolim.righthand.application.core.compute;

import cn.tolim.righthand.application.core.compute.domain.RightHandComputeNode;
import cn.tolim.righthand.application.core.compute.domain.RightHandComputeReservation;
import cn.tolim.righthand.application.core.compute.mapper.RightHandComputeNodeMapper;
import cn.tolim.righthand.application.core.compute.mapper.RightHandComputeReservationMapper;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.PreDestroy;
import java.util.*;
import java.util.concurrent.*;
import org.springframework.boot.context.event.ApplicationReadyEvent;
import org.springframework.context.event.EventListener;
import org.springframework.stereotype.Component;

@Component
public class ComputeHealthMonitor {
    private final RightHandComputeNodeMapper nodes;
    private final ComputeNodeHealthService health;
    private final ComputeHealthPolicy policy;
    private final RightHandComputeReservationMapper reservations;
    private final ComputeReservationReconciler reconciler;
    private final Set<String> pending = ConcurrentHashMap.newKeySet();
    private final ScheduledExecutorService timer = Executors.newSingleThreadScheduledExecutor(r -> {
        var t = new Thread(r, "compute-health-timer");
        t.setDaemon(true);
        return t;
    });
    private final ThreadPoolExecutor executor = new ThreadPoolExecutor(
            2,
            2,
            30,
            TimeUnit.SECONDS,
            new ArrayBlockingQueue<>(20),
            r -> {
                var t = new Thread(r, "compute-health");
                t.setDaemon(true);
                return t;
            },
            new ThreadPoolExecutor.AbortPolicy());

    public ComputeHealthMonitor(
            RightHandComputeNodeMapper nodes,
            ComputeNodeHealthService health,
            ComputeHealthPolicy policy,
            RightHandComputeReservationMapper reservations,
            ComputeReservationReconciler reconciler) {
        this.nodes = nodes;
        this.health = health;
        this.policy = policy;
        this.reservations = reservations;
        this.reconciler = reconciler;
    }

    @EventListener(ApplicationReadyEvent.class)
    public void start() {
        timer.scheduleWithFixedDelay(
                () -> {
                    try {
                        inspect();
                    } catch (Exception unavailable) {
                    }
                },
                5,
                5,
                TimeUnit.SECONDS);
    }

    public void inspect() {
        if (policy.enabled()) inspectHealth();
        if (policy.reconciliationEnabled()) inspectReservations();
    }

    private void inspectHealth() {
        long cutoff = System.currentTimeMillis() - policy.intervalMillis();
        var targets = nodes.selectList(Wrappers.<RightHandComputeNode>lambdaQuery()
                .select(RightHandComputeNode::getNodeKey)
                .eq(RightHandComputeNode::getState, "ACTIVE")
                .isNotNull(RightHandComputeNode::getDraftWorkerId)
                .and(q -> q.isNull(RightHandComputeNode::getHealthCheckedAt)
                        .or()
                        .lt(RightHandComputeNode::getHealthCheckedAt, new Date(cutoff)))
                .orderByAsc(RightHandComputeNode::getHealthCheckedAt)
                .orderByAsc(RightHandComputeNode::getNodeKey)
                .last("LIMIT 20"));
        for (var target : targets) {
            String key = target.getNodeKey();
            if (!pending.add(key)) continue;
            try {
                executor.execute(() -> {
                    try {
                        health.refresh(key, 1L);
                    } catch (Exception expected) {
                    } finally {
                        pending.remove(key);
                    }
                });
            } catch (RejectedExecutionException busy) {
                pending.remove(key);
            }
        }
    }

    private void inspectReservations() {
        var targets = reservations.selectList(Wrappers.<RightHandComputeReservation>lambdaQuery()
                .select(RightHandComputeReservation::getRequestKey)
                .in(RightHandComputeReservation::getState, List.of("SUBMITTED", "UNKNOWN"))
                .isNotNull(RightHandComputeReservation::getWorkerJobId)
                .lt(
                        RightHandComputeReservation::getUpdateTime,
                        new Date(System.currentTimeMillis() - policy.reconciliationIntervalMillis()))
                .orderByAsc(RightHandComputeReservation::getUpdateTime)
                .orderByAsc(RightHandComputeReservation::getRequestKey)
                .last("LIMIT 10"));
        for (var target : targets) {
            String key = "job:" + target.getRequestKey();
            if (!pending.add(key)) continue;
            try {
                executor.execute(() -> {
                    try {
                        reconciler.reconcile(target.getRequestKey());
                    } catch (Exception unavailable) {
                    } finally {
                        pending.remove(key);
                    }
                });
            } catch (RejectedExecutionException busy) {
                pending.remove(key);
            }
        }
    }

    @PreDestroy
    public void close() {
        timer.shutdownNow();
        executor.shutdownNow();
    }
}
