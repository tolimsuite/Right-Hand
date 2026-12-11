package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.retry.BackoffPolicy;
import cn.tolim.righthand.communal.retry.ExponentialBackoff;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskReclaimer;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.RetryPromoter;
import cn.tolim.righthand.task.TaskRecoveryService;
import cn.tolim.righthand.task.TaskWorker;
import cn.tolim.righthand.task.WorkerRuntime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class WorkerConfiguration {

    @Bean
    public BackoffPolicy backoffPolicy() {
        return ExponentialBackoff.of(Duration.ofMillis(500), 2.0, Duration.ofSeconds(30));
    }

    @Bean
    public RetryPromoter retryPromoter(DelayedTaskScheduler delayedTaskScheduler, TaskQueue taskQueue) {
        return new RetryPromoter(delayedTaskScheduler, taskQueue);
    }

    @Bean
    public TaskRecoveryService taskRecoveryService(TaskReclaimer taskReclaimer, TaskRepository taskRepository,
                                                   TaskQueue taskQueue, TaskProgressPublisher progressPublisher,
                                                   @Value("${right-hand.worker.stale-min-idle:5m}")
                                                   Duration staleMinIdle,
                                                   @Value("${right-hand.worker.maintenance-batch:20}")
                                                   int maintenanceBatch) {
        return new TaskRecoveryService(taskReclaimer, taskRepository, taskQueue, progressPublisher, staleMinIdle,
                maintenanceBatch);
    }

    @Bean
    public TaskWorker taskWorker(TaskQueue taskQueue, TaskRepository taskRepository, AgentGateway agentGateway,
                                 CanvasOperationApplier operationApplier, TaskProgressPublisher progressPublisher,
                                 BillingGateway billingGateway, AssetRepository assetRepository,
                                 ApprovalRepository approvalRepository, BackoffPolicy backoffPolicy,
                                 DelayedTaskScheduler delayedTaskScheduler,
                                 @Value("${right-hand.worker.max-attempts:5}") int maxAttempts) {
        return new TaskWorker(taskQueue, taskRepository, agentGateway, operationApplier, progressPublisher,
                billingGateway, assetRepository, approvalRepository, backoffPolicy, delayedTaskScheduler, maxAttempts);
    }

    @Bean(initMethod = "start", destroyMethod = "close")
    @ConditionalOnProperty(name = "right-hand.worker.enabled", havingValue = "true", matchIfMissing = true)
    public WorkerRuntime workerRuntime(TaskWorker taskWorker, RetryPromoter retryPromoter,
                                       TaskRecoveryService taskRecoveryService,
                                       @Value("${right-hand.worker.worker-idle:2s}") Duration workerIdle,
                                       @Value("${right-hand.worker.maintenance-interval:30s}")
                                       Duration maintenanceInterval,
                                       @Value("${right-hand.worker.maintenance-batch:20}")
                                       int maintenanceBatch) {
        return new WorkerRuntime(taskWorker::runOnce, () -> retryPromoter.promote(maintenanceBatch),
                taskRecoveryService::recoverStale, workerIdle, maintenanceInterval);
    }
}
