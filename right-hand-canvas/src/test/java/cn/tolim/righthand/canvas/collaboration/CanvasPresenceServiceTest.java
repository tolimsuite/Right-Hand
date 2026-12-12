package cn.tolim.righthand.canvas.collaboration;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasCursor;
import cn.tolim.righthand.domain.canvas.CanvasParticipant;
import cn.tolim.righthand.domain.canvas.CanvasParticipantUpdate;
import cn.tolim.righthand.domain.canvas.CanvasPresenceRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasPresenceServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Duration TTL = Duration.ofSeconds(30);
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");

    private final ExistingCanvases canvases = new ExistingCanvases(Set.of(CANVAS_ID));
    private final Presence presence = new Presence();
    private final CanvasPresenceService service = new CanvasPresenceService(
            canvases, presence, Clock.fixed(NOW, ZoneOffset.UTC), TTL);

    @Test
    void heartbeatTouchesPresenceWithoutLoadingTheCanvas() {
        CanvasParticipantUpdate update = new CanvasParticipantUpdate("alice", "Alice",
                new CanvasCursor(1.5, 2.5), List.of(Id.generate()));

        CanvasParticipant participant = service.heartbeat(CANVAS_ID, update);

        assertEquals(update, participant.update());
        assertEquals(NOW, participant.lastSeenAt());
        assertEquals(NOW.plus(TTL), presence.expiresAt("alice"));
        assertEquals(List.of(CANVAS_ID), canvases.existenceChecks);
    }

    @Test
    void heartbeatRejectsAnUnknownCanvasWithoutTouchingPresence() {
        Id unknown = Id.generate();

        BizException exception = assertThrows(BizException.class,
                () -> service.heartbeat(unknown, new CanvasParticipantUpdate("alice", null, null, null)));

        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, exception.errorCode());
        assertEquals(List.of(unknown.value()), exception.arguments());
        assertEquals(List.of(unknown), canvases.existenceChecks);
        assertEquals(List.of(), presence.touched);
    }

    @Test
    void activeReturnsParticipantsWithoutLoadingTheCanvas() {
        service.heartbeat(CANVAS_ID, new CanvasParticipantUpdate("alice", "Alice", null, List.of()));

        List<CanvasParticipant> active = service.active(CANVAS_ID);

        assertEquals(List.of("alice"), active.stream().map(CanvasParticipant::participantId).toList());
    }

    @Test
    void activeRejectsAnUnknownCanvas() {
        Id unknown = Id.generate();

        BizException exception = assertThrows(BizException.class, () -> service.active(unknown));

        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, exception.errorCode());
        assertEquals(List.of(unknown), canvases.existenceChecks);
    }

    private static final class ExistingCanvases implements CanvasRepository {

        private final Set<Id> existing;
        private final List<Id> existenceChecks = new ArrayList<>();

        private ExistingCanvases(Set<Id> existing) {
            this.existing = Set.copyOf(existing);
        }

        @Override
        public boolean exists(Id canvasId) {
            existenceChecks.add(canvasId);
            return existing.contains(canvasId);
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            throw new AssertionError("presence must not load the canvas");
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            throw new AssertionError("presence must not list canvases");
        }

        @Override
        public long count() {
            throw new AssertionError("presence must not count canvases");
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            throw new AssertionError("presence must not save canvases");
        }

        @Override
        public void delete(Id canvasId) {
            throw new AssertionError("presence must not delete canvases");
        }
    }

    private static final class Presence implements CanvasPresenceRepository {

        private final Map<String, CanvasParticipant> participants = new LinkedHashMap<>();
        private final Map<String, Instant> expiries = new LinkedHashMap<>();
        private final List<CanvasParticipant> touched = new ArrayList<>();

        @Override
        public void touch(Id canvasId, CanvasParticipant participant, Instant expiresAt) {
            touched.add(participant);
            participants.put(participant.participantId(), participant);
            expiries.put(participant.participantId(), expiresAt);
        }

        @Override
        public List<CanvasParticipant> active(Id canvasId, Instant now) {
            return participants.values().stream()
                    .filter(participant -> expiries.get(participant.participantId()).isAfter(now))
                    .toList();
        }

        @Override
        public boolean remove(Id canvasId, String participantId) {
            expiries.remove(participantId);
            return participants.remove(participantId) != null;
        }

        Instant expiresAt(String participantId) {
            return expiries.get(participantId);
        }
    }
}
