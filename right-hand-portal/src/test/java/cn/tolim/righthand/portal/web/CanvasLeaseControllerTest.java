package cn.tolim.righthand.portal.web;

import cn.tolim.righthand.canvas.lease.EditLeaseService;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import cn.tolim.righthand.request.web.GlobalExceptionHandler;
import cn.tolim.righthand.request.web.RequestContextFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.security.core.Authentication;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.MvcResult;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.HashSet;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.when;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.delete;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.put;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class CanvasLeaseControllerTest {

    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id NODE_ID = Id.of("33333333-3333-3333-3333-333333333333");
    private static final String ACQUIRE_PATH = "/apis/right-hand.tolim.cn/v1/canvases/{canvasId}/leases";
    private static final String LEASE_PATH = ACQUIRE_PATH + "/{nodeId}";

    private final MutableClock clock = new MutableClock(Instant.parse("2026-12-12T00:00:00Z"));
    private final LeaseFixture fixture = new LeaseFixture();
    private final EditLeaseService leaseService = new EditLeaseService(fixture, fixture, clock);
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new CanvasLeaseController(leaseService))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void acquireGrantsALeaseForTheAuthenticatedSubject() throws Exception {
        MvcResult result = mockMvc.perform(post(ACQUIRE_PATH, CANVAS_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\",\"ttlSeconds\":60}".formatted(NODE_ID.value())))
                .andExpect(status().isCreated())
                .andExpect(header().string("Location", ACQUIRE_PATH.replace("{canvasId}", CANVAS_ID.value())
                        + "/" + NODE_ID.value()))
                .andExpect(jsonPath("$.nodeId").value(NODE_ID.value()))
                .andExpect(jsonPath("$.token").isNotEmpty())
                .andExpect(jsonPath("$.expiresAt").value("2026-12-12T00:01:00Z"))
                .andReturn();

        String token = new ObjectMapper().readTree(result.getResponse().getContentAsString())
                .get("token").asText();
        LeaseRecord stored = fixture.find(CANVAS_ID, NODE_ID).orElseThrow();
        assertEquals("sub-1", stored.holder());
        assertEquals(token, stored.token());
    }

    @Test
    void acquireDefaultsTheTtl() throws Exception {
        mockMvc.perform(post(ACQUIRE_PATH, CANVAS_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(NODE_ID.value())))
                .andExpect(status().isCreated())
                .andExpect(jsonPath("$.expiresAt").value("2026-12-12T00:00:30Z"));
    }

    @Test
    void acquireRejectsANodeHeldByAnotherSubject() throws Exception {
        fixture.store(new LeaseRecord(CANVAS_ID, NODE_ID, "sub-2", "other-token",
                clock.instant().plusSeconds(60)));

        mockMvc.perform(post(ACQUIRE_PATH, CANVAS_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(NODE_ID.value())))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANVAS_2012"));
    }

    @Test
    void acquireRejectsAnUnknownCanvas() throws Exception {
        mockMvc.perform(post(ACQUIRE_PATH, Id.generate().value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(NODE_ID.value())))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2004"));
    }

    @Test
    void acquireRejectsAnUnauthenticatedRequest() throws Exception {
        mockMvc.perform(post(ACQUIRE_PATH, CANVAS_ID.value())
                        .contentType(APPLICATION_JSON)
                        .content("{\"nodeId\":\"%s\"}".formatted(NODE_ID.value())))
                .andExpect(status().isUnauthorized())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1006"));
    }

    @Test
    void acquireRejectsAMissingNodeId() throws Exception {
        mockMvc.perform(post(ACQUIRE_PATH, CANVAS_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));
    }

    @Test
    void renewExtendsTheHeldLease() throws Exception {
        String token = leaseService.acquire(CANVAS_ID, NODE_ID, "sub-1", Duration.ofSeconds(30)).token();
        clock.advance(Duration.ofSeconds(20));

        mockMvc.perform(put(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"token\":\"%s\",\"ttlSeconds\":60}".formatted(token)))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.nodeId").value(NODE_ID.value()))
                .andExpect(jsonPath("$.token").value(token))
                .andExpect(jsonPath("$.expiresAt").value("2026-12-12T00:01:20Z"));
    }

    @Test
    void renewRejectsAnExpiredLease() throws Exception {
        fixture.store(new LeaseRecord(CANVAS_ID, NODE_ID, "sub-1", "stale-token",
                clock.instant().plusSeconds(10)));
        clock.advance(Duration.ofSeconds(20));

        mockMvc.perform(put(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"token\":\"stale-token\"}"))
                .andExpect(status().isGone())
                .andExpect(jsonPath("$.code").value("CANVAS_2014"));
    }

    @Test
    void renewRejectsAnotherSubjectEvenWithTheToken() throws Exception {
        String token = leaseService.acquire(CANVAS_ID, NODE_ID, "sub-2", Duration.ofSeconds(60)).token();

        mockMvc.perform(put(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"token\":\"%s\"}".formatted(token)))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANVAS_2012"));
    }

    @Test
    void renewRejectsAnUnknownLease() throws Exception {
        mockMvc.perform(put(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .contentType(APPLICATION_JSON)
                        .content("{\"token\":\"not-a-lease\"}"))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("CANVAS_2013"));
    }

    @Test
    void releaseRemovesTheHeldLease() throws Exception {
        String token = leaseService.acquire(CANVAS_ID, NODE_ID, "sub-1", Duration.ofSeconds(60)).token();

        mockMvc.perform(delete(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .param("token", token))
                .andExpect(status().isNoContent());

        assertFalse(fixture.find(CANVAS_ID, NODE_ID).isPresent());
    }

    @Test
    void releaseIsIdempotentForAMissingLease() throws Exception {
        mockMvc.perform(delete(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .param("token", "not-a-lease"))
                .andExpect(status().isNoContent());
    }

    @Test
    void releaseRejectsAForeignToken() throws Exception {
        String token = leaseService.acquire(CANVAS_ID, NODE_ID, "sub-1", Duration.ofSeconds(60)).token();

        mockMvc.perform(delete(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .param("token", "not-a-lease"))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANVAS_2012"));

        assertTrue(fixture.find(CANVAS_ID, NODE_ID).isPresent());
        assertEquals(token, fixture.find(CANVAS_ID, NODE_ID).orElseThrow().token());
    }

    @Test
    void releaseRejectsAMissingToken() throws Exception {
        leaseService.acquire(CANVAS_ID, NODE_ID, "sub-1", Duration.ofSeconds(60));

        mockMvc.perform(delete(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1")))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(fixture.find(CANVAS_ID, NODE_ID).isPresent());
    }

    @Test
    void releaseRejectsAnotherSubjectEvenWithTheToken() throws Exception {
        String token = leaseService.acquire(CANVAS_ID, NODE_ID, "sub-2", Duration.ofSeconds(60)).token();

        mockMvc.perform(delete(LEASE_PATH, CANVAS_ID.value(), NODE_ID.value())
                        .principal(actor("sub-1"))
                        .param("token", token))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("CANVAS_2012"));

        assertTrue(fixture.find(CANVAS_ID, NODE_ID).isPresent());
    }

    private static Authentication actor(String subject) {
        Authentication authentication = mock(Authentication.class);
        when(authentication.getName()).thenReturn(subject);
        return authentication;
    }

    private static final class LeaseFixture implements CanvasRepository, CanvasEditLeaseRepository {

        private final Set<Id> canvases = new HashSet<>(Set.of(CANVAS_ID));
        private final Map<String, LeaseRecord> leases = new HashMap<>();

        void store(LeaseRecord lease) {
            leases.put(key(lease.canvasId(), lease.nodeId()), lease);
        }

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return canvases.contains(canvasId)
                    ? Optional.of(new Canvas(canvasId, 0, List.of(), List.of()))
                    : Optional.empty();
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.of();
        }

        @Override
        public long count() {
            return canvases.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            canvases.add(canvas.id());
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }

        @Override
        public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
            return Optional.ofNullable(leases.get(key(canvasId, nodeId)));
        }

        @Override
        public Optional<LeaseRecord> findByToken(String token) {
            return leases.values().stream().filter(lease -> token.equals(lease.token())).findFirst();
        }

        @Override
        public List<LeaseRecord> findByCanvas(Id canvasId) {
            return leases.values().stream().filter(lease -> lease.canvasId().equals(canvasId)).toList();
        }

        @Override
        public void save(LeaseRecord lease) {
            store(lease);
        }

        @Override
        public void delete(Id canvasId, Id nodeId) {
            leases.remove(key(canvasId, nodeId));
        }

        private static String key(Id canvasId, Id nodeId) {
            return canvasId.value() + "/" + nodeId.value();
        }
    }

    private static final class MutableClock extends Clock {

        private final AtomicReference<Instant> now;

        private MutableClock(Instant start) {
            this.now = new AtomicReference<>(start);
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
            return now.get();
        }

        private void advance(Duration duration) {
            now.updateAndGet(current -> current.plus(duration));
        }
    }
}
