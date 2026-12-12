package cn.tolim.righthand.infra.config;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.domain.asset.ObjectStorage;
import cn.tolim.righthand.infra.asset.JdbcAssetRepository;
import cn.tolim.righthand.infra.asset.LocalFileObjectStorage;
import cn.tolim.righthand.infra.asset.S3ObjectStorage;
import cn.tolim.righthand.infra.asset.S3ObjectStorageConfig;
import cn.tolim.righthand.infra.billing.JdbcBillingLimitRepository;
import cn.tolim.righthand.infra.canvas.CanvasCodec;
import cn.tolim.righthand.infra.canvas.JdbcCanvasCommentRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasDocumentRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasSnapshotRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasTemplateRepository;
import cn.tolim.righthand.infra.canvas.JdbcEditLeaseRepository;
import cn.tolim.righthand.infra.canvas.JdbcNodeMediaVersionRepository;
import cn.tolim.righthand.infra.canvas.JdbcOperationLogRepository;
import cn.tolim.righthand.infra.canvas.JdbcShareRepository;
import cn.tolim.righthand.infra.canvas.RedisCanvasPresenceRepository;
import cn.tolim.righthand.infra.channel.JdbcChannelAdminRepository;
import cn.tolim.righthand.infra.channel.JdbcChannelInvocationRepository;
import cn.tolim.righthand.infra.channel.JdbcChannelRepository;
import cn.tolim.righthand.infra.channel.JdbcChannelSettingsRepository;
import cn.tolim.righthand.infra.media.JdbcSubjectProfileRepository;
import cn.tolim.righthand.infra.media.JdbcVoiceProfileRepository;
import cn.tolim.righthand.infra.queue.RedisDelayedTaskScheduler;
import cn.tolim.righthand.infra.queue.RedisStreamTaskQueue;
import cn.tolim.righthand.infra.queue.RedisStreamTaskReclaimer;
import cn.tolim.righthand.infra.queue.SpringStreamGateway;
import cn.tolim.righthand.infra.task.JdbcTaskRepository;
import cn.tolim.righthand.infra.usage.JdbcUsageQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.jdbc.core.simple.JdbcClient;

import javax.sql.DataSource;
import java.net.InetAddress;
import java.net.UnknownHostException;
import java.nio.file.Path;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
public class PersistenceConfiguration {

    private static final String TASK_GROUP = "right-hand-task-workers";
    private static final String STORAGE_TYPE_LOCAL = "local";
    private static final String STORAGE_TYPE_S3 = "s3";

    @Bean
    public JdbcClient jdbcClient(DataSource dataSource) {
        return JdbcClient.create(dataSource);
    }

    @Bean
    public CanvasCodec canvasCodec(ObjectMapper objectMapper) {
        return new CanvasCodec(objectMapper);
    }

    @Bean
    public JdbcCanvasRepository canvasRepository(JdbcClient jdbcClient, CanvasCodec canvasCodec) {
        return new JdbcCanvasRepository(jdbcClient, canvasCodec);
    }

    @Bean
    public JdbcOperationLogRepository operationLogRepository(JdbcClient jdbcClient) {
        return new JdbcOperationLogRepository(jdbcClient);
    }

    @Bean
    public JdbcCanvasSnapshotRepository canvasSnapshotRepository(JdbcClient jdbcClient, CanvasCodec canvasCodec) {
        return new JdbcCanvasSnapshotRepository(jdbcClient, canvasCodec);
    }

    @Bean
    public JdbcCanvasDocumentRepository canvasDocumentRepository(JdbcClient jdbcClient, CanvasCodec canvasCodec) {
        return new JdbcCanvasDocumentRepository(jdbcClient, canvasCodec);
    }

    @Bean
    public JdbcEditLeaseRepository canvasEditLeaseRepository(JdbcClient jdbcClient) {
        return new JdbcEditLeaseRepository(jdbcClient);
    }

    @Bean
    public JdbcTaskRepository taskRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcTaskRepository(jdbcClient, objectMapper);
    }

    @Bean
    public JdbcUsageQuery usageQuery(JdbcClient jdbcClient) {
        return new JdbcUsageQuery(jdbcClient);
    }

    @Bean
    public JdbcBillingLimitRepository billingLimitRepository(JdbcClient jdbcClient) {
        return new JdbcBillingLimitRepository(jdbcClient);
    }

    @Bean
    public JdbcAssetRepository assetRepository(JdbcClient jdbcClient) {
        return new JdbcAssetRepository(jdbcClient);
    }

    @Bean
    public JdbcShareRepository shareRepository(JdbcClient jdbcClient) {
        return new JdbcShareRepository(jdbcClient);
    }

    @Bean
    public JdbcVoiceProfileRepository voiceProfileRepository(JdbcClient jdbcClient) {
        return new JdbcVoiceProfileRepository(jdbcClient);
    }

    @Bean
    public JdbcSubjectProfileRepository subjectProfileRepository(JdbcClient jdbcClient) {
        return new JdbcSubjectProfileRepository(jdbcClient);
    }

    @Bean
    public JdbcCanvasCommentRepository canvasCommentRepository(JdbcClient jdbcClient) {
        return new JdbcCanvasCommentRepository(jdbcClient);
    }

    @Bean
    public JdbcNodeMediaVersionRepository nodeMediaVersionRepository(JdbcClient jdbcClient) {
        return new JdbcNodeMediaVersionRepository(jdbcClient);
    }

    @Bean
    public JdbcCanvasTemplateRepository canvasTemplateRepository(JdbcClient jdbcClient, CanvasCodec canvasCodec) {
        return new JdbcCanvasTemplateRepository(jdbcClient, canvasCodec);
    }

    @Bean
    public RedisCanvasPresenceRepository canvasPresenceRepository(StringRedisTemplate redisTemplate,
                                                                 ObjectMapper objectMapper) {
        return new RedisCanvasPresenceRepository(redisTemplate, objectMapper);
    }

    @Bean
    public ObjectStorage objectStorage(
            @Value("${right-hand.storage.type:local}") String type,
            @Value("${right-hand.storage.root:./data/assets}") String rootDirectory,
            @Value("${right-hand.storage.s3.endpoint:}") String endpoint,
            @Value("${right-hand.storage.s3.region:}") String region,
            @Value("${right-hand.storage.s3.bucket:}") String bucket,
            @Value("${right-hand.storage.s3.access-key:}") String accessKey,
            @Value("${right-hand.storage.s3.secret-key:}") String secretKey,
            @Value("${right-hand.storage.s3.path-style:true}") boolean pathStyle) {
        return switch (type) {
            case STORAGE_TYPE_LOCAL -> new LocalFileObjectStorage(Path.of(rootDirectory));
            case STORAGE_TYPE_S3 -> new S3ObjectStorage(
                    new S3ObjectStorageConfig(endpoint, region, bucket, accessKey, secretKey, pathStyle));
            default -> throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, "right-hand.storage.type");
        };
    }

    @Bean
    public JdbcChannelRepository channelRepository(JdbcClient jdbcClient) {
        return new JdbcChannelRepository(jdbcClient);
    }

    @Bean
    public JdbcChannelSettingsRepository channelSettingsRepository(JdbcClient jdbcClient) {
        return new JdbcChannelSettingsRepository(jdbcClient);
    }

    @Bean
    public JdbcChannelAdminRepository channelConfigurationRepository(JdbcClient jdbcClient) {
        return new JdbcChannelAdminRepository(jdbcClient);
    }

    @Bean
    public JdbcChannelInvocationRepository channelInvocationRepository(JdbcClient jdbcClient) {
        return new JdbcChannelInvocationRepository(jdbcClient);
    }

    @Bean
    public RedisStreamTaskQueue taskQueue(StringRedisTemplate redisTemplate,
                                          @Value("${right-hand.task.stream:right-hand:tasks}") String stream) {
        return new RedisStreamTaskQueue(new SpringStreamGateway(redisTemplate), stream, TASK_GROUP, consumerId(),
                Duration.ofSeconds(2));
    }

    @Bean
    public RedisStreamTaskReclaimer taskReclaimer(StringRedisTemplate redisTemplate,
                                                  @Value("${right-hand.task.stream:right-hand:tasks}")
                                                  String stream) {
        return new RedisStreamTaskReclaimer(new SpringStreamGateway(redisTemplate), stream, TASK_GROUP, consumerId());
    }

    @Bean
    public RedisDelayedTaskScheduler delayedTaskScheduler(StringRedisTemplate redisTemplate) {
        return new RedisDelayedTaskScheduler(redisTemplate);
    }

    private static String consumerId() {
        String host;
        try {
            host = InetAddress.getLocalHost().getHostName();
        } catch (UnknownHostException unresolvable) {
            host = "unknown-host";
        }
        return host + "-" + ProcessHandle.current().pid();
    }
}
