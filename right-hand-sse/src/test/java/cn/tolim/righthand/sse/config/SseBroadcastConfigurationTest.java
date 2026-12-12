package cn.tolim.righthand.sse.config;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.store.InMemorySseEventStore;
import cn.tolim.righthand.sse.stream.RedisSseEventRelay;
import cn.tolim.righthand.sse.stream.SseBroadcastService;
import cn.tolim.righthand.sse.stream.SseEmitterRegistry;
import cn.tolim.righthand.sse.stream.SseEventRelay;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.boot.test.context.runner.ApplicationContextRunner;
import org.springframework.data.redis.core.StringRedisTemplate;

import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;

class SseBroadcastConfigurationTest {

    private static final String CHANNEL = "right-hand:sse:broadcast";
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    private final SseEmitterRegistry registry = new SseEmitterRegistry(MAPPER);
    private final SseBroadcastService broadcastService = new SseBroadcastService(new InMemorySseEventStore(), registry);

    @Test
    void redisBroadcastStaysOffUnlessThePropertyEnablesIt() {
        new ApplicationContextRunner()
                .withUserConfiguration(SseBroadcastConfiguration.class)
                .withBean(StringRedisTemplate.class, () -> template)
                .withBean(ObjectMapper.class, () -> MAPPER)
                .withBean(SseEmitterRegistry.class, () -> registry)
                .withBean(SseBroadcastService.class, () -> broadcastService)
                .run(context -> {
                    assertTrue(context.getBeansOfType(SseEventRelay.class).isEmpty());

                    context.getBean(SseBroadcastService.class).appendAndBroadcast(Id.generate(),
                            SseEventType.TASK_PROGRESS, new TaskProgressData(Id.generate(), 10, "step"));

                    verify(template, never()).convertAndSend(anyString(), anyString());
                });
    }

    @Test
    void theConfiguredRelayBroadcastsThroughRedis() {
        SseEventRelay relay = new SseBroadcastConfiguration().sseEventRelay(broadcastService, registry, template,
                MAPPER, CHANNEL);
        Id taskId = Id.generate();

        SseEvent event = broadcastService.appendAndBroadcast(taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 25, "step"));

        assertInstanceOf(RedisSseEventRelay.class, relay);
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(template).convertAndSend(eq(CHANNEL), payload.capture());
        assertTrue(payload.getValue().contains(event.taskId().value()));
    }
}
