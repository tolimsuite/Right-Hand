package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.DefaultMessage;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.nio.charset.StandardCharsets;
import java.time.Instant;
import java.util.List;
import java.util.concurrent.CopyOnWriteArrayList;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisSseEventRelayTest {

    private static final String CHANNEL = "right-hand:sse:broadcast";
    private static final Instant AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    private final List<SseEvent> fannedOut = new CopyOnWriteArrayList<>();

    @Test
    void publishesTheEncodedEventOnTheBroadcastChannel() {
        RedisSseEventRelay relay = new RedisSseEventRelay(template, MAPPER, fannedOut::add, CHANNEL);
        SseEvent event = progressEvent(Id.generate());

        relay.publish(event);

        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(template).convertAndSend(eq(CHANNEL), payload.capture());
        assertTrue(payload.getValue().contains("\"origin\""));
        assertTrue(payload.getValue().contains("\"event\""));
        assertTrue(payload.getValue().contains(event.taskId().value()));
        assertTrue(fannedOut.isEmpty());
    }

    @Test
    void deliversAnotherInstancesEventToTheLocalFanout() {
        RedisSseEventRelay publisher = new RedisSseEventRelay(template, MAPPER, fannedOut::add, CHANNEL);
        RedisSseEventRelay receiver = new RedisSseEventRelay(template, MAPPER, fannedOut::add, CHANNEL);
        SseEvent event = progressEvent(Id.generate());
        publisher.publish(event);

        receiver.receive(message(bodyOf(template)), null);

        assertEquals(List.of(event), fannedOut);
    }

    @Test
    void ignoresItsOwnBroadcast() {
        RedisSseEventRelay relay = new RedisSseEventRelay(template, MAPPER, fannedOut::add, CHANNEL);
        relay.publish(progressEvent(Id.generate()));

        relay.receive(message(bodyOf(template)), null);

        assertTrue(fannedOut.isEmpty());
    }

    @Test
    void dropsAnUnreadablePayload() {
        RedisSseEventRelay relay = new RedisSseEventRelay(template, MAPPER, fannedOut::add, CHANNEL);

        relay.receive(message("not-json"), null);
        relay.receive(message("{\"event\":{\"seq\":1}}"), null);

        assertTrue(fannedOut.isEmpty());
    }

    @Test
    void publishKeepsLocalDeliveryWhenRedisFails() {
        when(template.convertAndSend(eq(CHANNEL), anyString()))
                .thenThrow(new RedisSystemException("boom", new RuntimeException("down")));
        RedisSseEventRelay relay = new RedisSseEventRelay(template, MAPPER, fannedOut::add, CHANNEL);

        assertDoesNotThrow(() -> relay.publish(progressEvent(Id.generate())));
        assertTrue(fannedOut.isEmpty());
    }

    private static SseEvent progressEvent(Id taskId) {
        return new SseEvent(1, taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 25, "step"), AT);
    }

    private static String bodyOf(StringRedisTemplate template) {
        ArgumentCaptor<String> payload = ArgumentCaptor.forClass(String.class);
        verify(template).convertAndSend(eq(CHANNEL), payload.capture());
        return payload.getValue();
    }

    private static Message message(String body) {
        return new DefaultMessage(CHANNEL.getBytes(StandardCharsets.UTF_8), body.getBytes(StandardCharsets.UTF_8));
    }
}
