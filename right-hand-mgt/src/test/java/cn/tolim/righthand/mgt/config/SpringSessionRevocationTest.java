package cn.tolim.righthand.mgt.config;

import org.junit.jupiter.api.Test;
import org.springframework.data.redis.RedisConnectionFailureException;
import org.springframework.session.FindByIndexNameSessionRepository;
import org.springframework.session.Session;

import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class SpringSessionRevocationTest {

    private final FindByIndexNameSessionRepository<Session> sessions = sessions();
    private final SpringSessionRevocation revocation = new SpringSessionRevocation(sessions);

    @Test
    void deletesEverySessionIndexedUnderThePrincipal() {
        Session first = session("s-1");
        Session second = session("s-2");
        when(sessions.findByPrincipalName("sub-1")).thenReturn(Map.of("s-1", first, "s-2", second));

        revocation.revokeAll("sub-1");

        verify(sessions).deleteById("s-1");
        verify(sessions).deleteById("s-2");
    }

    @Test
    void keepsTheStatusChangeWhenTheSessionStoreIsUnavailable() {
        when(sessions.findByPrincipalName("sub-1"))
                .thenThrow(new RedisConnectionFailureException("unavailable"));

        assertDoesNotThrow(() -> revocation.revokeAll("sub-1"));
    }

    @SuppressWarnings("unchecked")
    private static FindByIndexNameSessionRepository<Session> sessions() {
        return mock(FindByIndexNameSessionRepository.class);
    }

    private static Session session(String sessionId) {
        Session session = mock(Session.class);
        when(session.getId()).thenReturn(sessionId);
        return session;
    }
}
