package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.AfterEach;
import org.junit.jupiter.api.Test;
import org.springframework.mock.web.MockFilterChain;
import org.springframework.mock.web.MockHttpServletRequest;
import org.springframework.mock.web.MockHttpServletResponse;
import org.springframework.mock.web.MockHttpSession;
import org.springframework.security.authentication.UsernamePasswordAuthenticationToken;
import org.springframework.security.core.context.SecurityContextHolder;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class AccountStatusFilterTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");
    private static final Duration CACHE_TTL = Duration.ofSeconds(30);

    private final MutableClock clock = new MutableClock(NOW);
    private final UserRepository users = mock(UserRepository.class);
    private final AccountStatusFilter filter = new AccountStatusFilter(users,
            new SecurityResponses(new ObjectMapper()), clock, CACHE_TTL);

    @AfterEach
    void clearSecurityContext() {
        SecurityContextHolder.clearContext();
    }

    @Test
    void activeAccountsPassThrough() throws Exception {
        when(users.findByBrainIdSubject("alice")).thenReturn(Optional.of(user("alice", UserStatus.ACTIVE)));
        authenticate("alice");
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/me"),
                new MockHttpServletResponse(), chain);

        assertNotNull(chain.getRequest());
    }

    @Test
    void disabledAccountsAreRejectedAndTheirSessionInvalidated() throws Exception {
        when(users.findByBrainIdSubject("alice")).thenReturn(Optional.of(user("alice", UserStatus.DISABLED)));
        authenticate("alice");
        MockHttpServletRequest request = new MockHttpServletRequest("GET",
                "/apis/right-hand.tolim.cn/v1/me");
        MockHttpSession session = new MockHttpSession();
        request.setSession(session);
        MockHttpServletResponse response = new MockHttpServletResponse();
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(request, response, chain);

        assertEquals(401, response.getStatus());
        assertTrue(response.getContentAsString().contains("\"code\":\"COMMUNAL_1006\""));
        assertTrue(session.isInvalid());
        assertNull(SecurityContextHolder.getContext().getAuthentication());
        assertNull(chain.getRequest());
    }

    @Test
    void subjectsWithoutALocalAccountAreRejected() throws Exception {
        when(users.findByBrainIdSubject("ghost")).thenReturn(Optional.empty());
        authenticate("ghost");
        MockHttpServletResponse response = new MockHttpServletResponse();

        filter.doFilter(new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/me"), response,
                new MockFilterChain());

        assertEquals(401, response.getStatus());
    }

    @Test
    void anonymousRequestsSkipTheAccountLookup() throws Exception {
        MockFilterChain chain = new MockFilterChain();

        filter.doFilter(new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/assets/x/content"),
                new MockHttpServletResponse(), chain);

        assertNotNull(chain.getRequest());
        verifyNoInteractions(users);
    }

    @Test
    void accountStatusIsCachedForTheConfiguredTtl() throws Exception {
        when(users.findByBrainIdSubject("alice")).thenReturn(Optional.of(user("alice", UserStatus.ACTIVE)));
        authenticate("alice");

        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());
        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());
        verify(users, times(1)).findByBrainIdSubject("alice");

        clock.advance(CACHE_TTL.plusSeconds(1));
        filter.doFilter(request(), new MockHttpServletResponse(), new MockFilterChain());
        verify(users, times(2)).findByBrainIdSubject("alice");
    }

    private static MockHttpServletRequest request() {
        return new MockHttpServletRequest("GET", "/apis/right-hand.tolim.cn/v1/me");
    }

    private static void authenticate(String subject) {
        SecurityContextHolder.getContext().setAuthentication(
                new UsernamePasswordAuthenticationToken(subject, "n/a", List.of()));
    }

    private static User user(String subject, UserStatus status) {
        return User.register(subject, null, null, NOW).withStatus(status, NOW);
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
