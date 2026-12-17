package com.righthand.server.web;

import com.righthand.audit.domain.AuditAction;
import com.righthand.audit.service.AuditLogService;
import com.righthand.audit.service.RecordAuditCommand;
import com.righthand.core.web.TraceContext;
import com.righthand.identity.service.IdentityService;
import com.righthand.support.ApiPaths;
import com.righthand.support.error.UnauthorizedException;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import java.io.IOException;
import java.util.Set;
import java.util.concurrent.TimeUnit;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.security.autoconfigure.web.servlet.SecurityFilterProperties;
import org.springframework.core.annotation.Order;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

@Component
@Order(SecurityFilterProperties.DEFAULT_FILTER_ORDER + 1)
public class AuditRequestFilter extends OncePerRequestFilter {
    private static final Logger LOG = LoggerFactory.getLogger(AuditRequestFilter.class);
    private static final Set<String> AUDITED_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AuditLogService auditLogService;
    private final IdentityService identityService;

    public AuditRequestFilter(AuditLogService auditLogService, IdentityService identityService) {
        this.auditLogService = auditLogService;
        this.identityService = identityService;
    }

    @Override
    protected boolean shouldNotFilter(HttpServletRequest request) {
        if (!AUDITED_METHODS.contains(request.getMethod())) {
            return true;
        }
        String path = apiPath(request);
        return !path.equals(ApiPaths.API_PATH) && !path.startsWith(ApiPaths.API_PATH + "/");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        long startNanos = System.nanoTime();
        filterChain.doFilter(request, response);
        long durationMs = TimeUnit.NANOSECONDS.toMillis(System.nanoTime() - startNanos);
        recordSafely(request, response, durationMs);
    }

    private void recordSafely(HttpServletRequest request, HttpServletResponse response, long durationMs) {
        String traceId = TraceContext.traceId(request);
        try {
            auditLogService.record(new RecordAuditCommand(
                    traceId,
                    currentActorUserId(),
                    request.getMethod(),
                    apiPath(request),
                    response.getStatus(),
                    durationMs,
                    AuditAction.fromHttpMethod(request.getMethod()).name()));
        } catch (RuntimeException exception) {
            LOG.warn("Audit record failed method={} path={} status={} traceId={}",
                    request.getMethod(), apiPath(request), response.getStatus(), traceId, exception);
        }
    }

    private Long currentActorUserId() {
        try {
            return identityService.currentPrincipal().id();
        } catch (UnauthorizedException exception) {
            return null;
        }
    }

    private static String apiPath(HttpServletRequest request) {
        String path = request.getRequestURI();
        String contextPath = request.getContextPath();
        return contextPath.isEmpty() ? path : path.substring(contextPath.length());
    }
}
