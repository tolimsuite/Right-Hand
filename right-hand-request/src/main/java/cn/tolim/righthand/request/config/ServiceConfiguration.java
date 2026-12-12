package cn.tolim.righthand.request.config;

import cn.tolim.righthand.agent.HttpAgentGateway;
import cn.tolim.righthand.agent.HttpMemoryKernelGateway;
import cn.tolim.righthand.canvas.collaboration.CanvasCommentService;
import cn.tolim.righthand.canvas.node.CanvasNodeTypeCatalog;
import cn.tolim.righthand.canvas.operation.CanvasPreflightService;
import cn.tolim.righthand.canvas.collaboration.CanvasPresenceService;
import cn.tolim.righthand.canvas.snapshot.CanvasRestoreService;
import cn.tolim.righthand.canvas.sync.CanvasSyncStatusService;
import cn.tolim.righthand.canvas.template.CanvasTemplateService;
import cn.tolim.righthand.canvas.lease.EditLeaseService;
import cn.tolim.righthand.canvas.node.NodeMediaVersionService;
import cn.tolim.righthand.canvas.operation.OperationApplicationService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.asset.AssetRepository;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.billing.BillingGateway;
import cn.tolim.righthand.domain.billing.BillingLimitRepository;
import cn.tolim.righthand.domain.canvas.CanvasCommentRepository;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasOperationApplier;
import cn.tolim.righthand.domain.canvas.CanvasPresenceRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.CanvasSnapshotRepository;
import cn.tolim.righthand.domain.canvas.CanvasTemplateRepository;
import cn.tolim.righthand.domain.canvas.NodeMediaVersionRepository;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.media.SubjectProfileRepository;
import cn.tolim.righthand.domain.media.VoiceProfileRepository;
import cn.tolim.righthand.domain.memory.MemoryKernelGateway;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.sse.TaskProgressPublisher;
import cn.tolim.righthand.domain.task.AgentGateway;
import cn.tolim.righthand.domain.task.TaskQueue;
import cn.tolim.righthand.domain.task.TaskRepository;
import cn.tolim.righthand.domain.usage.UsageQuery;
import cn.tolim.righthand.ops.BillingLimitService;
import cn.tolim.righthand.ops.JdbcApprovalRepository;
import cn.tolim.righthand.ops.JdbcAuditRepository;
import cn.tolim.righthand.ops.JdbcBillingService;
import cn.tolim.righthand.ops.UsageService;
import cn.tolim.righthand.plugin.image.ImageDerivativeService;
import cn.tolim.righthand.plugin.profile.SubjectProfileService;
import cn.tolim.righthand.plugin.profile.VoiceProfileService;
import cn.tolim.righthand.plugin.video.FfmpegRunner;
import cn.tolim.righthand.plugin.video.VideoCompositionService;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;
import cn.tolim.righthand.sse.store.RedisSseEventStore;
import cn.tolim.righthand.sse.stream.SseBroadcastService;
import cn.tolim.righthand.sse.stream.SseEmitterRegistry;
import cn.tolim.righthand.sse.store.SseEventStore;
import cn.tolim.righthand.sse.stream.SseReplay;
import cn.tolim.righthand.sse.stream.SseTaskProgressPublisher;
import cn.tolim.righthand.task.history.CreationHistoryService;
import cn.tolim.righthand.task.submission.TaskCancellationService;
import cn.tolim.righthand.task.submission.TaskSubmissionService;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.http.client.JdkClientHttpRequestFactory;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.web.client.RestClient;

import java.net.http.HttpClient;
import java.nio.file.Path;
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
                                                         CanvasSnapshotRepository canvasSnapshotRepository,
                                                         CanvasEditLeaseRepository canvasEditLeaseRepository) {
        return new OperationApplicationService(canvasRepository, documentRepository, operationLogRepository,
                canvasSnapshotRepository, canvasEditLeaseRepository);
    }

    @Bean
    public CanvasNodeTypeCatalog canvasNodeTypeCatalog() {
        return new CanvasNodeTypeCatalog();
    }

    @Bean
    public CanvasPreflightService canvasPreflightService(CanvasRepository canvasRepository) {
        return new CanvasPreflightService(canvasRepository);
    }

    @Bean
    public CanvasRestoreService canvasRestoreService(CanvasRepository canvasRepository,
                                                     CanvasSnapshotRepository canvasSnapshotRepository,
                                                     CanvasDocumentRepository canvasDocumentRepository) {
        return new CanvasRestoreService(canvasRepository, canvasSnapshotRepository, canvasDocumentRepository);
    }

    @Bean
    public EditLeaseService editLeaseService(CanvasEditLeaseRepository leaseRepository,
                                             CanvasRepository canvasRepository) {
        return new EditLeaseService(leaseRepository, canvasRepository);
    }

    @Bean
    public CanvasSyncStatusService canvasSyncStatusService(CanvasEditLeaseRepository leaseRepository,
                                                           TaskRepository taskRepository) {
        return new CanvasSyncStatusService(leaseRepository, taskRepository);
    }

    @Bean
    public CanvasCommentService canvasCommentService(CanvasRepository canvasRepository,
                                                     CanvasCommentRepository commentRepository) {
        return new CanvasCommentService(canvasRepository, commentRepository, Clock.systemUTC());
    }

    @Bean
    public CanvasPresenceService canvasPresenceService(CanvasRepository canvasRepository,
                                                       CanvasPresenceRepository presenceRepository,
                                                       @Value("${right-hand.canvas.presence-ttl:30s}")
                                                       Duration presenceTtl) {
        return new CanvasPresenceService(canvasRepository, presenceRepository, Clock.systemUTC(), presenceTtl);
    }

    @Bean
    public NodeMediaVersionService nodeMediaVersionService(CanvasRepository canvasRepository,
                                                           NodeMediaVersionRepository versionRepository) {
        return new NodeMediaVersionService(canvasRepository, versionRepository, Clock.systemUTC());
    }

    @Bean
    public CanvasTemplateService canvasTemplateService(CanvasRepository canvasRepository,
                                                       CanvasDocumentRepository documentRepository,
                                                       CanvasTemplateRepository templateRepository) {
        return new CanvasTemplateService(canvasRepository, documentRepository, templateRepository,
                Clock.systemUTC());
    }

    @Bean
    public AgentGateway agentGateway(@Value("${right-hand.agent.base-url:http://localhost:8000}") String baseUrl,
                                     @Value("${right-hand.internal.token:}") String internalToken,
                                     @Value("${right-hand.agent.connect-timeout:5s}") Duration connectTimeout,
                                     @Value("${right-hand.agent.read-timeout:120s}") Duration readTimeout) {
        return new HttpAgentGateway(restClient(connectTimeout, readTimeout), baseUrl, internalToken);
    }

    @Bean
    public MemoryKernelGateway memoryKernelGateway(
            @Value("${right-hand.agent.base-url:http://localhost:8000}") String baseUrl,
            @Value("${right-hand.internal.token:}") String internalToken,
            @Value("${right-hand.agent.connect-timeout:5s}") Duration connectTimeout,
            @Value("${right-hand.agent.read-timeout:120s}") Duration readTimeout) {
        return new HttpMemoryKernelGateway(restClient(connectTimeout, readTimeout), baseUrl, internalToken);
    }

    static RestClient restClient(Duration connectTimeout, Duration readTimeout) {
        Validate.notNull(connectTimeout, "connectTimeout");
        Validate.notNull(readTimeout, "readTimeout");
        HttpClient httpClient = HttpClient.newBuilder().connectTimeout(connectTimeout).build();
        JdkClientHttpRequestFactory factory = new JdkClientHttpRequestFactory(httpClient);
        factory.setReadTimeout(readTimeout);
        return RestClient.builder().requestFactory(factory).build();
    }

    @Bean
    public TaskSubmissionService taskSubmissionService(TaskRepository taskRepository, TaskQueue taskQueue) {
        return new TaskSubmissionService(taskRepository, taskQueue);
    }

    @Bean
    public TaskCancellationService taskCancellationService(TaskRepository taskRepository,
                                                           AgentGateway agentGateway,
                                                           BillingGateway billingGateway,
                                                           TaskProgressPublisher progressPublisher,
                                                           ApprovalRepository approvalRepository) {
        return new TaskCancellationService(taskRepository, agentGateway, billingGateway, progressPublisher,
                approvalRepository);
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
    public SseTaskProgressPublisher sseTaskProgressPublisher(SseBroadcastService sseBroadcastService) {
        return new SseTaskProgressPublisher(sseBroadcastService);
    }

    @Bean
    public JdbcBillingService billingGateway(JdbcClient jdbcClient, AuditRepository auditRepository,
                                            BillingLimitRepository billingLimitRepository, UsageQuery usageQuery,
                                            NotificationPublisher notificationPublisher,
                                            @Value("${right-hand.billing.wallet-id:"
                                                    + "00000000-0000-0000-0000-000000000001}") String walletId) {
        return new JdbcBillingService(jdbcClient, auditRepository, billingLimitRepository, usageQuery,
                Clock.systemUTC(), new Id(walletId), notificationPublisher);
    }

    @Bean
    public BillingLimitService billingLimitService(BillingLimitRepository billingLimitRepository,
                                                   @Value("${right-hand.billing.wallet-id:"
                                                           + "00000000-0000-0000-0000-000000000001}")
                                                   String walletId) {
        return new BillingLimitService(billingLimitRepository, new Id(walletId), Clock.systemUTC());
    }

    @Bean
    public UsageService usageService(UsageQuery usageQuery,
                                     @Value("${right-hand.billing.wallet-id:"
                                             + "00000000-0000-0000-0000-000000000001}") String walletId) {
        return new UsageService(usageQuery, new Id(walletId), Clock.systemUTC());
    }

    @Bean
    public ApprovalRepository approvalRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcApprovalRepository(jdbcClient, objectMapper);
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

    @Bean
    public ImageDerivativeService imageDerivativeService(
            AssetRepository assetRepository,
            ObjectStorage objectStorage,
            @Value("${right-hand.image-derivative.max-source-bytes:33554432}") long maxSourceBytes,
            @Value("${right-hand.image-derivative.max-source-pixels:40000000}") long maxSourcePixels) {
        return new ImageDerivativeService(assetRepository, objectStorage, Clock.systemUTC(), maxSourceBytes,
                maxSourcePixels);
    }

    @Bean
    public VoiceProfileService voiceProfileService(VoiceProfileRepository voiceProfileRepository,
                                                   AssetRepository assetRepository) {
        return new VoiceProfileService(voiceProfileRepository, assetRepository, Clock.systemUTC());
    }

    @Bean
    public VideoCompositionService videoCompositionService(
            AssetRepository assetRepository,
            ObjectStorage objectStorage,
            @Value("${right-hand.media.ffmpeg-path:ffmpeg}") String ffmpegPath,
            @Value("${right-hand.media.video-timeout:120s}") Duration videoTimeout,
            @Value("${right-hand.media.video-work-dir:${java.io.tmpdir}}") String videoWorkDir,
            @Value("${right-hand.media.video-max-input-bytes:268435456}") long maxInputBytes,
            @Value("${right-hand.media.video-max-output-bytes:268435456}") long maxOutputBytes) {
        FfmpegRunner ffmpegRunner = FfmpegRunner.deferred(ffmpegPath, videoTimeout);
        return new VideoCompositionService(assetRepository, objectStorage, Clock.systemUTC(), ffmpegRunner,
                Path.of(videoWorkDir), maxInputBytes, maxOutputBytes);
    }

    @Bean
    public SubjectProfileService subjectProfileService(SubjectProfileRepository subjectProfileRepository,
                                                       AssetRepository assetRepository) {
        return new SubjectProfileService(subjectProfileRepository, assetRepository, Clock.systemUTC());
    }
}
