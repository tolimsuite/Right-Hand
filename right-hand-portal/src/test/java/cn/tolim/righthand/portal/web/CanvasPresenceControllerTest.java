package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.canvas.collaboration.CanvasPresenceService;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasParticipant;
import cn.tolim.righthand.domain.canvas.CanvasParticipantUpdate;
import cn.tolim.righthand.domain.canvas.CanvasPresenceRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;

class CanvasPresenceControllerTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Duration TTL = Duration.ofSeconds(30);
    private static final Id CANVAS_ID = Id.of("11111111-1111-1111-1111-111111111111");
    private static final String NODE_ID = "22222222-2222-2222-2222-222222222222";

    private final MutableClock clock = new MutableClock(NOW);
    private final Canvases canvases = new Canvases();
    private final Presence presence = new Presence();
    private final CanvasPresenceService presenceService = new CanvasPresenceService(canvases, presence, clock, TTL);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasPresenceController(presenceService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void heartbeatReturns200WithTheEchoedParticipant() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"participantId":"alice","displayName":"Alice","cursor":{"x":12.5,"y":-3.0},
                                 "selectedNodeIds":["%s"]}
                                """.formatted(NODE_ID)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participantId").value("alice"))
                .andExpect(jsonPath("$.displayName").value("Alice"))
                .andExpect(jsonPath("$.cursorX").value(12.5))
                .andExpect(jsonPath("$.cursorY").value(-3.0))
                .andExpect(jsonPath("$.selectedNodeIds[0]").value(NODE_ID))
                .andExpect(jsonPath("$.lastSeenAt").value(NOW.toString()));

        assertEquals(NOW.plus(TTL), presence.expiryOf("alice"));
    }

    @Test
    void heartbeatWithoutACursorOrSelectionLeavesThemEmpty() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"participantId\":\"bob\"}"))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.displayName").doesNotExist())
                .andExpect(jsonPath("$.cursorX").doesNotExist())
                .andExpect(jsonPath("$.selectedNodeIds.length()").value(0));
    }

    @Test
    void heartbeatRejectsMalformedPayloads() throws Exception {
        canvases.store(CANVAS_ID);

        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"participantId\":\" \"}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"participantId\":\"alice\",\"cursor\":{\"x\":1.0}}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"participantId":"alice","selectedNodeIds":[%s]}
                                """.formatted(String.join(",", Collections.nCopies(33, "\"" + NODE_ID + "\"")))))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"participantId\":\"alice\",\"selectedNodeIds\":[\"not-a-uuid\"]}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value(CommunalErrorCode.INVALID_ARGUMENT.code()));
    }

    @Test
    void heartbeatRejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(post("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"participantId\":\"alice\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));
    }

    @Test
    void listReturnsTheLiveParticipantsInParticipantOrder() throws Exception {
        canvases.store(CANVAS_ID);
        presenceService.heartbeat(CANVAS_ID, new CanvasParticipantUpdate(
                "carol", "Carol", null, List.of()));
        presenceService.heartbeat(CANVAS_ID, new CanvasParticipantUpdate(
                "alice", "Alice", null, List.of()));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants.length()").value(2))
                .andExpect(jsonPath("$.participants[0].participantId").value("alice"))
                .andExpect(jsonPath("$.participants[1].participantId").value("carol"));
    }

    @Test
    void listDropsParticipantsWhoseLeaseExpired() throws Exception {
        canvases.store(CANVAS_ID);
        presenceService.heartbeat(CANVAS_ID, new CanvasParticipantUpdate(
                "alice", "Alice", null, List.of()));
        clock.advance(TTL);
        presenceService.heartbeat(CANVAS_ID, new CanvasParticipantUpdate(
                "bob", "Bob", null, List.of()));
        clock.advance(Duration.ofSeconds(1));

        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.participants.length()").value(1))
                .andExpect(jsonPath("$.participants[0].participantId").value("bob"));
    }

    @Test
    void listRejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(get("/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/presence", CANVAS_ID.value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value(CanvasErrorCode.CANVAS_NOT_FOUND.code()));
    }

    private static final class Canvases implements CanvasRepository {

        private final Map<Id, Canvas> stored = new LinkedHashMap<>();

        void store(Id canvasId) {
            stored.put(canvasId, new Canvas(canvasId, 0, List.of(), List.of()));
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(stored.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(stored.values());
        }

        @Override
        public long count() {
            return stored.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            stored.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            stored.remove(canvasId);
        }
    }

    private static final class Presence implements CanvasPresenceRepository {

        private final Map<String, CanvasParticipant> participants = new LinkedHashMap<>();
        private final Map<String, Instant> expiries = new LinkedHashMap<>();

        @Override
        public void touch(Id canvasId, CanvasParticipant participant, Instant expiresAt) {
            participants.put(participant.participantId(), participant);
            expiries.put(participant.participantId(), expiresAt);
        }

        @Override
        public List<CanvasParticipant> active(Id canvasId, Instant now) {
            return participants.values().stream()
                    .filter(participant -> expiries.get(participant.participantId()).isAfter(now))
                    .sorted((left, right) -> left.participantId().compareTo(right.participantId()))
                    .toList();
        }

        @Override
        public boolean remove(Id canvasId, String participantId) {
            expiries.remove(participantId);
            return participants.remove(participantId) != null;
        }

        Instant expiryOf(String participantId) {
            return expiries.get(participantId);
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
