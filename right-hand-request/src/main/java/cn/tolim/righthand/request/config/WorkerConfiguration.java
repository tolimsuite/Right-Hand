package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.retry.BackoffPolicy;
import cn.tolim.righthand.communal.retry.ExponentialBackoff;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.channel.ChannelGateway;
import cn.tolim.righthand.domain.channel.ChannelInvocationRepository;
import cn.tolim.righthand.domain.channel.ChannelRepository;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskReclaimer;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.task.media.MediaTaskService;
import cn.tolim.righthand.task.media.MediaTaskSubmissionService;
import cn.tolim.righthand.task.media.ModelAdmissionLimiter;
import cn.tolim.righthand.task.media.ProviderPollingService;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import cn.tolim.righthand.task.worker.RetryPromoter;
import cn.tolim.righthand.task.worker.TaskRecoveryService;
import cn.tolim.righthand.task.worker.TaskWorker;
import cn.tolim.righthand.task.worker.WorkerRuntime;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

import java.time.Clock;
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
    public ModelAdmissionLimiter modelAdmissionLimiter(
            @Value("${right-hand.media.max-concurrent-per-model:2}") int maxConcurrentPerModel) {
        return new ModelAdmissionLimiter(maxConcurrentPerModel, Clock.systemUTC());
    }

    @Bean
    public MediaTaskSubmissionService mediaTaskSubmissionService(TaskSubmissionService taskSubmissionService,
                                                                 VoiceProfileRepository voiceProfileRepository) {
        return new MediaTaskSubmissionService(taskSubmissionService, voiceProfileRepository);
    }

    @Bean
    public MediaTaskService mediaTaskService(TaskRepository taskRepository, ChannelRepository channelRepository,
                                             ChannelGateway channelGateway,
                                             ChannelInvocationRepository channelInvocationRepository,
                                             MemoryKernelGateway memoryKernel,
                                             AssetRepository assetRepository,
                                             BillingGateway billingGateway,
                                             TaskProgressPublisher progressPublisher,
                                             ModelAdmissionLimiter modelAdmissionLimiter,
                                             BackoffPolicy backoffPolicy, DelayedTaskScheduler delayedTaskScheduler,
                                             ProviderPollingService providerPollingService,
                                             @Value("${right-hand.media.provider-poll-interval:5s}")
                                             Duration providerPollInterval,
                                             @Value("${right-hand.worker.max-attempts:5}") int maxAttempts) {
        return new MediaTaskService(taskRepository, channelRepository, channelGateway, channelInvocationRepository,
                memoryKernel, assetRepository, billingGateway, progressPublisher, modelAdmissionLimiter,
                Clock.systemUTC(), backoffPolicy, delayedTaskScheduler, providerPollingService, providerPollInterval,
                maxAttempts);
    }

    @Bean
    public TaskWorker taskWorker(TaskQueue taskQueue, TaskRepository taskRepository, AgentGateway agentGateway,
                                 CanvasOperationApplier operationApplier, TaskProgressPublisher progressPublisher,
                                 BillingGateway billingGateway, AssetRepository assetRepository,
                                 ApprovalRepository approvalRepository, MediaTaskService mediaTaskService,
                                 BackoffPolicy backoffPolicy, DelayedTaskScheduler delayedTaskScheduler,
                                 @Value("${right-hand.worker.max-attempts:5}") int maxAttempts) {
        return new TaskWorker(taskQueue, taskRepository, agentGateway, operationApplier, progressPublisher,
                billingGateway, assetRepository, approvalRepository, mediaTaskService, backoffPolicy,
                delayedTaskScheduler, maxAttempts);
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
