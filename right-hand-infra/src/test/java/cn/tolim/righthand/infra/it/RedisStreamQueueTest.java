package cn.tolim.righthand.infra.it;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.infra.queue.RedisStreamTaskQueue;
import cn.tolim.righthand.infra.queue.RedisStreamTaskReclaimer;
import cn.tolim.righthand.infra.queue.SpringStreamGateway;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class RedisStreamQueueTest {

    private static final String REDIS_IMAGE = "redis:7-alpine";
    private static final int REDIS_PORT = 6379;
    private static final String STREAM = "right-hand:test:tasks";
    private static final String GROUP = "test-group";
    private static final String CONSUMER = "consumer-1";
    private static final Duration POLL_TIMEOUT = Duration.ofMillis(200);

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(REDIS_IMAGE).withExposedPorts(REDIS_PORT);

    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate template;

    @BeforeEach
    void connect() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(REDIS_PORT));
        connectionFactory.afterPropertiesSet();
        template = new StringRedisTemplate(connectionFactory);
        template.delete(STREAM);
    }

    @AfterEach
    void disconnect() {
        connectionFactory.destroy();
    }

    @Test
    void polledMessagesRoundTripThroughTheStream() {
        RedisStreamTaskQueue queue = queue();
        Id taskId = Id.generate();

        queue.enqueue(taskId);

        TaskMessage polled = queue.poll().orElseThrow();
        assertEquals(taskId, polled.taskId());

        queue.acknowledge(polled);
        assertTrue(queue.poll().isEmpty());
    }

    @Test
    void reclaimReturnsAMessageThatWasNeverAcknowledged() {
        RedisStreamTaskQueue queue = queue();
        Id taskId = Id.generate();

        queue.enqueue(taskId);
        TaskMessage polled = queue.poll().orElseThrow();

        RedisStreamTaskReclaimer reclaimer = new RedisStreamTaskReclaimer(
                new SpringStreamGateway(template), STREAM, GROUP, "reclaimer-1");
        List<TaskMessage> reclaimed = reclaimer.reclaimStale(Duration.ZERO, 10);

        assertEquals(List.of(polled), reclaimed);
    }

    private RedisStreamTaskQueue queue() {
        return new RedisStreamTaskQueue(new SpringStreamGateway(template), STREAM, GROUP, CONSUMER, POLL_TIMEOUT);
    }
}
