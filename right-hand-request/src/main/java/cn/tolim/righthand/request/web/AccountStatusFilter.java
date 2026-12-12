package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.domain.identity.User;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.domain.identity.UserStatus;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import jakarta.servlet.http.HttpSession;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.dao.DataAccessException;
import org.springframework.http.MediaType;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.concurrent.ConcurrentHashMap;

public final class AccountStatusFilter extends OncePerRequestFilter {

    private static final Logger log = LoggerFactory.getLogger(AccountStatusFilter.class);

    private final UserRepository users;
    private final ObjectMapper objectMapper;
    private final Clock clock;
    private final Duration cacheTtl;
    private final ConcurrentHashMap<String, CachedStatus> statusCache = new ConcurrentHashMap<>();

    public AccountStatusFilter(UserRepository users, ObjectMapper objectMapper, Clock clock, Duration cacheTtl) {
        this.users = Validate.notNull(users, "users");
        this.objectMapper = Validate.notNull(objectMapper, "objectMapper");
        this.clock = Validate.notNull(clock, "clock");
        this.cacheTtl = Validate.notNull(cacheTtl, "cacheTtl");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain chain)
            throws ServletException, IOException {
        Principal principal = request.getUserPrincipal();
        if (principal == null) {
            chain.doFilter(request, response);
            return;
        }
        UserStatus status;
        try {
            status = statusOf(principal.getName());
        } catch (DataAccessException failure) {
            log.error("account status lookup failed subject={} path={}", principal.getName(),
                    request.getRequestURI(), failure);
            write(response, request, CommunalErrorCode.SERVICE_UNAVAILABLE);
            return;
        }
        if (status == UserStatus.ACTIVE) {
            chain.doFilter(request, response);
            return;
        }
        HttpSession session = request.getSession(false);
        if (session != null) {
            session.invalidate();
        }
        log.info("request denied subject={} reason=account_disabled", principal.getName());
        write(response, request, CommunalErrorCode.FORBIDDEN);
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

    private void write(HttpServletResponse response, HttpServletRequest request, CommunalErrorCode errorCode)
            throws IOException {
        response.setStatus(errorCode.httpStatus().code());
        response.setContentType(MediaType.APPLICATION_JSON_VALUE);
        response.setCharacterEncoding(StandardCharsets.UTF_8.name());
        objectMapper.writeValue(response.getOutputStream(), ApiResponse.failure(request.getLocale(), errorCode));
    }

    private record CachedStatus(UserStatus status, Instant expiresAt) {
    }
}
