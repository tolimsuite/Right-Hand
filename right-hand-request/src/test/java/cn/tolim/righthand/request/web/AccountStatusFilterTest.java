package cn.tolim.righthand.request.web;

import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.Test;
import org.springframework.dao.DataAccessResourceFailureException;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;

import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class AccountStatusFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final String SUBJECT = "sub-1";

    private final UserRepository users = mock(UserRepository.class);
    private final AccountStatusFilter filter = new AccountStatusFilter(users, new ObjectMapper(),
            Clock.fixed(NOW, ZoneOffset.UTC), Duration.ofSeconds(30));

    @Test
    void passesAnonymousRequestsToTheChain() throws Exception {
        DispatchResult result = dispatch(request(null));

        assertTrue(result.chainInvoked());
        verify(users, never()).findByBrainIdSubject(anyString());
    }

    @Test
    void passesActiveAccountsToTheChain() throws Exception {
        when(users.findByBrainIdSubject(SUBJECT)).thenReturn(Optional.of(user(UserStatus.ACTIVE)));

        DispatchResult result = dispatch(request(SUBJECT));

        assertTrue(result.chainInvoked());
        assertEquals(200, result.response().getStatus());
    }

    @Test
    void deniesDisabledAccountsAndInvalidatesTheirSession() throws Exception {
        when(users.findByBrainIdSubject(SUBJECT)).thenReturn(Optional.of(user(UserStatus.DISABLED)));
        MockHttpServletRequest request = request(SUBJECT);
        MockHttpSession session = (MockHttpSession) request.getSession();

        DispatchResult result = dispatch(request);

        assertFalse(result.chainInvoked());
        assertEquals(403, result.response().getStatus());
        assertEquals("COMMUNAL_1007", errorCode(result.response()));
        assertTrue(session.isInvalid());
    }

    @Test
    void deniesSubjectsWithoutALocalAccount() throws Exception {
        when(users.findByBrainIdSubject(SUBJECT)).thenReturn(Optional.empty());

        DispatchResult result = dispatch(request(SUBJECT));

        assertFalse(result.chainInvoked());
        assertEquals(403, result.response().getStatus());
    }

    @Test
    void failsClosedWhenTheAccountLookupCannotReachTheDatabase() throws Exception {
        when(users.findByBrainIdSubject(SUBJECT))
                .thenThrow(new DataAccessResourceFailureException("database unavailable"));

        DispatchResult result = dispatch(request(SUBJECT));

        assertFalse(result.chainInvoked());
        assertEquals(503, result.response().getStatus());
        assertEquals("COMMUNAL_1012", errorCode(result.response()));
    }

    @Test
    void cachesTheStatusForTheConfiguredTtl() throws Exception {
        when(users.findByBrainIdSubject(SUBJECT)).thenReturn(Optional.of(user(UserStatus.ACTIVE)));

        dispatch(request(SUBJECT));
        dispatch(request(SUBJECT));

        verify(users).findByBrainIdSubject(SUBJECT);
    }

    private static User user(UserStatus status) {
        return User.register(SUBJECT, "Alice", null, NOW).withStatus(status, NOW);
    }

    private static MockHttpServletRequest request(String subject) {
        MockHttpServletRequest request = new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/me");
        if (subject != null) {
            request.setUserPrincipal((Principal) () -> subject);
        }
        return request;
    }

    private DispatchResult dispatch(MockHttpServletRequest request) throws Exception {
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();
        filter.doFilter(request, response, chain);
        return new DispatchResult(response, chain.getRequest() != null);
    }

    private static String errorCode(MockHttpServletResponse response) throws Exception {
        return new ObjectMapper().readTree(response.getContentAsString()).path("code").asText();
    }

    private record DispatchResult(MockHttpServletResponse response, boolean chainInvoked) {
    }
}
