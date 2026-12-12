package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.communal.id.TimeRange;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.Authentication;
import org.springframework.security.oauth2.core.OAuth2AuthenticationException;
import org.springframework.security.oauth2.core.OAuth2Error;

import java.time.Clock;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

class LoginAuditsTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    private final List<String> delegated = new ArrayList<>();
    private final RecordingAuditRepository audit = new RecordingAuditRepository();
    private final LoginAudits audits = new LoginAudits(
            (request, response, authentication) -> delegated.add("success"),
            (request, response, exception) -> delegated.add("failure"),
            audit, Clock.fixed(NOW, ZoneOffset.UTC));

    @Test
    void successfulPortalLoginsAreAuditedWithTheSubject() throws Exception {
        Authentication authentication = new UsernamePasswordAuthenticationToken("sub-1", "n/a");

        audits.onAuthenticationSuccess(new MockHttpServletRequest(), new MockHttpServletResponse(), authentication);

        AuditEvent event = audit.single();
        assertEquals(LoginAudits.SUCCESS_EVENT_CODE, event.code());
        assertEquals("sub-1", event.actorId());
        assertEquals(NOW, event.occurredAt());
        assertEquals("SUCCESS", event.details().get("outcome"));
        assertEquals(List.of("success"), delegated);
    }

    @Test
    void failedPortalLoginsAreAuditedWithoutCredentials() throws Exception {
        OAuth2AuthenticationException exception =
                new OAuth2AuthenticationException(new OAuth2Error("access_denied"));

        audits.onAuthenticationFailure(new MockHttpServletRequest(), new MockHttpServletResponse(), exception);

        AuditEvent event = audit.single();
        assertEquals(LoginAudits.FAILURE_EVENT_CODE, event.code());
        assertNull(event.actorId());
        assertEquals(Set.of("outcome", "reason"), event.details().keySet());
        assertEquals("FAILURE", event.details().get("outcome"));
        assertEquals("access_denied", event.details().get("reason"));
        assertEquals(List.of("failure"), delegated);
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
