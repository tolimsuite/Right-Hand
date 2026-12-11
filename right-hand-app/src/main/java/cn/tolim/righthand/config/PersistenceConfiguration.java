package cn.tolim.righthand.config;

import cn.tolim.righthand.infra.asset.JdbcAssetRepository;
import cn.tolim.righthand.infra.asset.LocalFileObjectStorage;
import cn.tolim.righthand.infra.canvas.CanvasCodec;
import cn.tolim.righthand.infra.canvas.JdbcCanvasRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasSnapshotRepository;
import cn.tolim.righthand.infra.canvas.JdbcOperationLogRepository;
import cn.tolim.righthand.infra.channel.JdbcChannelRepository;
import cn.tolim.righthand.infra.channel.JdbcChannelSettingsRepository;
import cn.tolim.righthand.infra.queue.RedisStreamTaskQueue;
import cn.tolim.righthand.infra.queue.SpringStreamGateway;
import cn.tolim.righthand.infra.task.JdbcTaskRepository;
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
    public JdbcTaskRepository taskRepository(JdbcClient jdbcClient, ObjectMapper objectMapper) {
        return new JdbcTaskRepository(jdbcClient, objectMapper);
    }

    @Bean
    public JdbcAssetRepository assetRepository(JdbcClient jdbcClient) {
        return new JdbcAssetRepository(jdbcClient);
    }

    @Bean
    public LocalFileObjectStorage objectStorage(
            @Value("${right-hand.storage.root:./data/assets}") String rootDirectory) {
        return new LocalFileObjectStorage(Path.of(rootDirectory));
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
    public RedisStreamTaskQueue taskQueue(StringRedisTemplate redisTemplate,
                                          @Value("${right-hand.task.stream:right-hand:tasks}") String stream) {
        return new RedisStreamTaskQueue(new SpringStreamGateway(redisTemplate), stream, TASK_GROUP, consumerId(),
                Duration.ofSeconds(2));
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
