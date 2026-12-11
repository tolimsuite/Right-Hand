package cn.tolim.righthand.infra.it;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.CanvasCursor;
import cn.tolim.righthand.domain.canvas.CanvasParticipant;
import cn.tolim.righthand.domain.canvas.CanvasParticipantUpdate;
import cn.tolim.righthand.infra.canvas.RedisCanvasPresenceRepository;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.connection.lettuce.LettuceConnectionFactory;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.testcontainers.containers.GenericContainer;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class RedisCanvasPresenceTest {

    private static final String REDIS_IMAGE = "redis:7-alpine";
    private static final int REDIS_PORT = 6379;

    @Container
    static final GenericContainer<?> REDIS = new GenericContainer<>(REDIS_IMAGE).withExposedPorts(REDIS_PORT);

    private LettuceConnectionFactory connectionFactory;
    private StringRedisTemplate template;
    private RedisCanvasPresenceRepository repository;

    @BeforeEach
    void connect() {
        connectionFactory = new LettuceConnectionFactory(REDIS.getHost(), REDIS.getMappedPort(REDIS_PORT));
        connectionFactory.afterPropertiesSet();
        template = new StringRedisTemplate(connectionFactory);
        repository = new RedisCanvasPresenceRepository(template, new ObjectMapper());
    }

    @AfterEach
    void disconnect() {
        connectionFactory.destroy();
    }

    @Test
    void touchWritesBothKeysWithATtl() {
        Id canvasId = Id.generate();
        Instant expiresAt = Instant.now().plusSeconds(60);
        CanvasParticipant participant = participantWithCursor("participant-1", "Ada");

        repository.touch(canvasId, participant, expiresAt);

        assertTrue(template.hasKey(membersKey(canvasId)));
        assertTrue(template.hasKey(expiryKey(canvasId)));
        assertTrue(template.getExpire(membersKey(canvasId)) > 0);
        assertTrue(template.getExpire(expiryKey(canvasId)) > 0);
        Double score = template.opsForZSet().score(expiryKey(canvasId), "participant-1");
        assertEquals((double) expiresAt.toEpochMilli(), score.doubleValue());
    }

    @Test
    void activeReturnsTheLiveParticipantsOrderedByParticipantId() {
        Id canvasId = Id.generate();
        Instant expiresAt = Instant.now().plusSeconds(60);
        CanvasParticipant second = participantWithoutCursor("participant-2");
        CanvasParticipant first = participantWithCursor("participant-1", "Ada");

        repository.touch(canvasId, second, expiresAt);
        repository.touch(canvasId, first, expiresAt);
        List<CanvasParticipant> active = repository.active(canvasId, Instant.now());

        assertEquals(List.of(first, second), active);
        assertEquals(first.update(), active.getFirst().update());
        assertEquals(first.lastSeenAt(), active.getFirst().lastSeenAt());
        assertEquals(new CanvasCursor(1.5, 2.5), active.getFirst().cursor());
        assertNull(active.get(1).displayName());
        assertEquals(List.of(), active.get(1).selectedNodeIds());
    }

    @Test
    void activePrunesParticipantsWhoseExpiryHasPassed() {
        Id canvasId = Id.generate();
        Instant now = Instant.now();
        repository.touch(canvasId, participantWithoutCursor("participant-1"), now.plusSeconds(1));
        repository.touch(canvasId, participantWithoutCursor("participant-2"), now.plusSeconds(60));

        List<CanvasParticipant> active = repository.active(canvasId, now.plusSeconds(2));

        assertEquals(List.of("participant-2"), active.stream().map(CanvasParticipant::participantId).toList());
        assertEquals(1, template.opsForZSet().size(expiryKey(canvasId)));
        assertTrue(template.opsForHash().hasKey(membersKey(canvasId), "participant-2"));
    }

    @Test
    void removeDeletesBothEntries() {
        Id canvasId = Id.generate();
        repository.touch(canvasId, participantWithCursor("participant-1", "Ada"), Instant.now().plusSeconds(60));

        assertTrue(repository.remove(canvasId, "participant-1"));
        assertFalse(repository.remove(canvasId, "participant-1"));
        assertFalse(template.opsForHash().hasKey(membersKey(canvasId), "participant-1"));
        assertNull(template.opsForZSet().score(expiryKey(canvasId), "participant-1"));
        assertTrue(repository.active(canvasId, Instant.now()).isEmpty());
    }

    private static CanvasParticipant participantWithCursor(String participantId, String displayName) {
        return new CanvasParticipant(new CanvasParticipantUpdate(participantId, displayName,
                new CanvasCursor(1.5, 2.5), List.of(Id.generate(), Id.generate())),
                Instant.parse("2026-12-11T00:00:00Z"));
    }

    private static CanvasParticipant participantWithoutCursor(String participantId) {
        return new CanvasParticipant(new CanvasParticipantUpdate(participantId, null, null, null),
                Instant.parse("2026-12-11T00:00:00Z"));
    }

    private static String membersKey(Id canvasId) {
        return "right-hand:canvas-presence:" + canvasId.value() + ":members";
    }

    private static String expiryKey(Id canvasId) {
        return "right-hand:canvas-presence:" + canvasId.value() + ":expiry";
    }
}
