package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

final class AccountStatusFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AccountStatusFilter.class);

    private final UserRepository users;
    private final SecurityResponses securityResponses;
    private final Clock clock;
    private final Duration cacheTtl;
    // Short-lived cache keeps the account check off the database on every request.
    private final ConcurrentHashMap<String, CachedStatus> statusCache = new ConcurrentHashMap<>();

    AccountStatusFilter(UserRepository users, SecurityResponses securityResponses, Clock clock, Duration cacheTtl) {
        this.users = Validate.notNull(users, "users");
        this.securityResponses = Validate.notNull(securityResponses, "securityResponses");
        this.clock = Validate.notNull(clock, "clock");
        this.cacheTtl = Validate.notNull(cacheTtl, "cacheTtl");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
        if (authentication == null || !authentication.isAuthenticated()
                || authentication instanceof AnonymousAuthenticationToken) {
            chain.doFilter(request, response);
            return;
        }
        String subject = authentication.getName();
        if (statusOf(subject) == UserStatus.ACTIVE) {
            chain.doFilter(request, response);
            return;
        }
        SecurityContextHolder.clearContext();
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        log.info("session revoked subject={} reason=account_disabled", subject);
        securityResponses.commence(request, response,
                new InsufficientAuthenticationException("account is disabled"));
    }

    private UserStatus statusOf(String subject) {
        Instant now = clock.instant();
        CachedStatus cached = statusCache.get(subject);
        if (cached != null && cached.expiresAt().isAfter(now)) {
            return cached.status();
        }
        UserStatus status = users.findByBrainIdSubject(subject).map(User::status).orElse(UserStatus.DISABLED);
        statusCache.put(subject, new CachedStatus(status, now.plus(cacheTtl)));
        return status;
    }

    private record CachedStatus(UserStatus status, Instant expiresAt) {
    }
}
