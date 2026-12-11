package cn.tolim.righthand.request.config;

import cn.tolim.righthand.agent.HttpAgentGateway;
import cn.tolim.righthand.canvas.CanvasPreflightService;
import cn.tolim.righthand.canvas.CanvasRestoreService;
import cn.tolim.righthand.canvas.CanvasSyncStatusService;
import cn.tolim.righthand.canvas.EditLeaseService;
import cn.tolim.righthand.canvas.OperationApplicationService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.ops.JdbcApprovalRepository;
import cn.tolim.righthand.ops.JdbcAuditRepository;
import cn.tolim.righthand.ops.JdbcBillingService;
import cn.tolim.righthand.ops.SlidingWindowRateLimiter;
import cn.tolim.righthand.sse.InMemorySseEventStore;
import cn.tolim.righthand.sse.RedisSseEventStore;
import cn.tolim.righthand.sse.SseBroadcastService;
import cn.tolim.righthand.sse.SseEmitterRegistry;
import cn.tolim.righthand.sse.SseEventStore;
import cn.tolim.righthand.sse.SseReplay;
import cn.tolim.righthand.sse.SseTaskProgressPublisher;
import cn.tolim.righthand.task.CreationHistoryService;
import cn.tolim.righthand.task.TaskCancellationService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class ServiceConfiguration {

    private static final String MEMORY_STORE = "memory";
    private static final String REDIS_STORE = "redis";

    @Bean
    public CanvasOperationApplier canvasOperationApplier(CanvasRepository canvasRepository,
                                                         CanvasDocumentRepository documentRepository,
                                                         OperationLogRepository operationLogRepository,
                                                         CanvasSnapshotRepository canvasSnapshotRepository) {
        return new OperationApplicationService(canvasRepository, documentRepository, operationLogRepository,
                canvasSnapshotRepository);
    }

    @Bean
    public CanvasPreflightService canvasPreflightService(CanvasRepository canvasRepository) {
        return new CanvasPreflightService(canvasRepository);
    }

    @Bean
    public CanvasRestoreService canvasRestoreService(CanvasRepository canvasRepository,
                                                     CanvasSnapshotRepository canvasSnapshotRepository) {
        return new CanvasRestoreService(canvasRepository, canvasSnapshotRepository);
    }

    @Bean
    public EditLeaseService editLeaseService(CanvasEditLeaseRepository leaseRepository) {
        return new EditLeaseService(leaseRepository);
    }

    @Bean
    public CanvasSyncStatusService canvasSyncStatusService(CanvasEditLeaseRepository leaseRepository,
                                                           TaskRepository taskRepository) {
        return new CanvasSyncStatusService(leaseRepository, taskRepository);
    }

    @Bean
    public AgentGateway agentGateway(@Value("${right-hand.agent.base-url:http://localhost:8000}") String baseUrl) {
        return new HttpAgentGateway(RestClient.builder().build(), baseUrl);
    }

    @Bean
    public TaskCancellationService taskCancellationService(TaskRepository taskRepository,
                                                           AgentGateway agentGateway,
                                                           BillingGateway billingGateway,
                                                           TaskProgressPublisher progressPublisher) {
        return new TaskCancellationService(taskRepository, agentGateway, billingGateway, progressPublisher);
    }

    @Bean
    public SseEventStore sseEventStore(@Value("${right-hand.sse.store:memory}") String store,
                                       StringRedisTemplate redisTemplate, ObjectMapper objectMapper) {
        return switch (store) {
            case MEMORY_STORE -> new InMemorySseEventStore();
            case REDIS_STORE -> new RedisSseEventStore(redisTemplate, objectMapper);
            default -> throw new IllegalStateException("Unknown right-hand.sse.store: " + store);
        };
    }

    @Bean
    public SseEmitterRegistry sseEmitterRegistry(ObjectMapper objectMapper,
                                                 @Value("${right-hand.sse.heartbeat-interval:15s}")
                                                 Duration heartbeatInterval) {
        return new SseEmitterRegistry(objectMapper, heartbeatInterval);
    }

    @Bean
    public SseBroadcastService sseBroadcastService(SseEventStore sseEventStore,
                                                   SseEmitterRegistry sseEmitterRegistry) {
        return new SseBroadcastService(sseEventStore, sseEmitterRegistry);
    }

    @Bean
    public SseReplay sseReplay(SseEventStore sseEventStore) {
        return new SseReplay(sseEventStore);
    }

    @Bean
    public SseTaskProgressPublisher sseTaskProgressPublisher(SseEventStore sseEventStore) {
        return new SseTaskProgressPublisher(sseEventStore);
    }

    @Bean
    public JdbcBillingService billingGateway(JdbcClient jdbcClient,
                                             @Value("${right-hand.billing.wallet-id:"
                                                     + "00000000-0000-0000-0000-000000000001}") String walletId) {
        return new JdbcBillingService(jdbcClient, new Id(walletId));
    }

    @Bean
    public ApprovalRepository approvalRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcApprovalRepository(jdbcClient, objectMapper);
    }

    @Bean
    public SlidingWindowRateLimiter slidingWindowRateLimiter(
            @Value("${right-hand.rate-limit.limit:60}") int limit,
            @Value("${right-hand.rate-limit.window:1m}") Duration window) {
        return new SlidingWindowRateLimiter(limit, window, Clock.systemUTC());
    }

    @Bean
    public AuditRepository auditRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcAuditRepository(jdbcClient, objectMapper);
    }

    @Bean
    public CreationHistoryService creationHistoryService(TaskRepository taskRepository,
                                                         AssetRepository assetRepository) {
        return new CreationHistoryService(taskRepository, assetRepository);
    }
}
