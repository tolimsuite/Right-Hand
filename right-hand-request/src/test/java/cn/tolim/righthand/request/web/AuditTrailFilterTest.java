package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletResponse;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;

import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;

class AuditTrailFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final String CHANNELS = "/apis/right-hand.tolim.cn/v1/channels";

    private final RecordingAuditRepository audit = new RecordingAuditRepository();
    private final AuditTrailFilter filter = new AuditTrailFilter(audit, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void recordsCompletedMutationsWithActorPathMethodAndStatus() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", CHANNELS);
        request.setUserPrincipal(() -> "sub-1");

        filter.doFilter(request, new MockHttpServletResponse(), statusChain(201));

        AuditEvent event = audit.single();
        assertEquals(AuditTrailFilter.CHANGE_EVENT_CODE, event.code());
        assertEquals("sub-1", event.actorId());
        assertEquals(NOW, event.occurredAt());
        assertEquals("POST", event.details().get("method"));
        assertEquals(CHANNELS, event.details().get("path"));
        assertEquals(201, event.details().get("status"));
    }

    @Test
    void recordsRejectedMutationsWithTheResponseStatus() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("PATCH", CHANNELS + "/any-id");

        filter.doFilter(request, new MockHttpServletResponse(), statusChain(409));

        assertEquals(409, audit.single().details().get("status"));
        assertNull(audit.single().actorId());
    }

    @Test
    void skipsReadRequests() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", CHANNELS);

        filter.doFilter(request, new MockHttpServletResponse(), statusChain(200));

        assertTrue(audit.events.isEmpty());
    }

    @Test
    void skipsMutationsOutsideTheBusinessPrefix() throws Exception {
        MockHttpServletRequest request = new MockHttpServletRequest("POST", "/login/oauth2/code/mgt");

        filter.doFilter(request, new MockHttpServletResponse(), statusChain(302));

        assertTrue(audit.events.isEmpty());
    }

    private static FilterChain statusChain(int status) {
        return (request, response) -> ((HttpServletResponse) response).setStatus(status);
    }

    private static final class RecordingAuditRepository implements AuditRepository {

        private final List<AuditEvent> events = new ArrayList<>();

        @Override
        public void append(AuditEvent event) {
            events.add(event);
        }

        @Override
        public List<AuditEvent> findByTimeRange(TimeRange range, int limit) {
            return List.copyOf(events);
        }

        private AuditEvent single() {
            assertEquals(1, events.size());
            return events.get(0);
        }
    }
}
