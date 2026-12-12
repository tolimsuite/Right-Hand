package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.audit.AuditEvent;
import cn.tolim.righthand.domain.audit.AuditRepository;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.security.Principal;
import java.time.Clock;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Set;

public final class AuditTrailFilter extends OncePerRequestFilter {

    public static final String CHANGE_EVENT_CODE = "MGT_CHANGE_APPLIED";

    private static final Set<String> CHANGE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final AuditRepository auditRepository;
    private final Clock clock;

    public AuditTrailFilter(AuditRepository auditRepository, Clock clock) {
        this.auditRepository = Validate.notNull(auditRepository, "auditRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (!records(request)) {
            filterChain.doFilter(request, response);
            return;
        }
        filterChain.doFilter(request, response);
        auditRepository.append(new AuditEvent(Id.generate(), CHANGE_EVENT_CODE, actor(request), clock.instant(),
                details(request, response)));
    }

    private static boolean records(HttpServletRequest request) {
        if (!CHANGE_METHODS.contains(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI();
        return path.equals(ApiRoutes.V1) || path.startsWith(ApiRoutes.V1 + "/");
    }

    private static String actor(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        return principal == null ? null : principal.getName();
    }

    private static Map<String, Object> details(HttpServletRequest request, HttpServletResponse response) {
        Map<String, Object> details = new LinkedHashMap<>();
        details.put("method", request.getMethod());
        details.put("path", request.getRequestURI());
        details.put("status", response.getStatus());
        return details;
    }
}
