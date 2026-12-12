package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Duration;
import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskResultData;
import cn.tolim.righthand.sse.event.TaskStatusData;

@Testcontainers(disabledWithoutDocker = true)
class RedisSseEventStoreRetentionTest {

    private static final String REDIS_IMAGE = "redis:7-alpine";
    private static final int REDIS_PORT = 6379;
    private static final int RETAINED = SseEventStore.RETAINED_EVENTS_PER_TASK;

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(REDIS_IMAGE).withExposedPorts(REDIS_PORT);

    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate template;
    private RedisSseEventStore store;

    @BeforeEach
    void connect() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(REDIS_PORT));
        connectionFactory.afterPropertiesSet();
        template = new StringRedisTemplate(connectionFactory);
        store = new RedisSseEventStore(template, new ObjectMapper());
    }

    @AfterEach
    void disconnect() {
        connectionFactory.destroy();
    }

    @Test
    void trimsTheJournalToTheNewestRetainedEvents() {
        Id taskId = Id.generate();
        int total = RETAINED + 20;
        for (int index = 0; index < total; index++) {
            appendProgress(taskId, index);
        }

        List<SseEvent> replayed = store.after(taskId, 0);

        assertEquals(RETAINED, replayed.size());
        assertEquals(total - RETAINED + 1L, replayed.getFirst().seq());
        assertEquals(total, replayed.getLast().seq());
        assertEquals(total - RETAINED + 1L, store.earliestSeq(taskId));
        assertEquals(RETAINED, template.opsForZSet().size(eventsKey(taskId)).intValue());
    }

    @Test
    void keepsTerminalEventsAfterTrimming() {
        Id taskId = Id.generate();
        for (int index = 0; index < RETAINED + 10; index++) {
            appendProgress(taskId, index);
        }
        SseEvent result = store.append(taskId, SseEventType.TASK_RESULT, new TaskResultData(taskId, List.of()));
        SseEvent terminal = store.append(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.SUCCEEDED, Instant.now()));

        List<SseEvent> replayed = store.after(taskId, result.seq() - 1);

        assertEquals(List.of(result.seq(), terminal.seq()), replayed.stream().map(SseEvent::seq).toList());
        assertEquals(List.of(SseEventType.TASK_RESULT, SseEventType.TASK_STATUS),
                replayed.stream().map(SseEvent::type).toList());
        assertEquals(RETAINED, store.after(taskId, 0).size());
        assertEquals(terminal.seq(), store.after(taskId, 0).getLast().seq());
    }

    @Test
    void keepsTheOneHourTtlWhileTrimming() {
        Id taskId = Id.generate();
        for (int index = 0; index < RETAINED + 1; index++) {
            appendProgress(taskId, index);
        }

        long eventsTtl = template.getExpire(eventsKey(taskId));
        long sequenceTtl = template.getExpire("right-hand:sse:seq:" + taskId.value());

        assertTrue(eventsTtl > 0 && eventsTtl <= Duration.ofHours(1).toSeconds());
        assertTrue(sequenceTtl > 0 && sequenceTtl <= Duration.ofHours(1).toSeconds());
    }

    private void appendProgress(Id taskId, int index) {
        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, index % 100, "tick"));
    }

    private static String eventsKey(Id taskId) {
        return "right-hand:sse:events:" + taskId.value();
    }
}
