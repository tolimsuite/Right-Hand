package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.request.config.RateLimiter;
import com.fasterxml.jackson.databind.ObjectMapper;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.springframework.core.Ordered;
import org.springframework.core.annotation.Order;
import org.springframework.http.MediaType;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.Principal;
import java.util.Set;

// Ported from zhush-boot4-ai-parent: the gateway chain applies the rate limit before quota checks.
@Component("rateLimitFilter")
@Order(Ordered.LOWEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final Set<String> WRITE_METHODS = Set.of("POST", "PUT", "PATCH", "DELETE");

    private final RateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(RateLimiter rateLimiter, ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        String bucket = bucketOf(request);
        if (bucket != null && !rateLimiter.tryAcquire(subjectOf(request) + ":" + bucket)) {
            response.setStatus(CommunalErrorCode.RATE_LIMITED.httpStatus().code());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getOutputStream(),
                    ApiResponse.failure(CommunalErrorCode.RATE_LIMITED));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static String bucketOf(HttpServletRequest request) {
        if (!WRITE_METHODS.contains(request.getMethod())) {
            return null;
        }
        String path = request.getRequestURI();
        if (isUnder(path, ApiRoutes.TASKS)) {
            return "tasks";
        }
        if (isUnder(path, ApiRoutes.UPLOADS)) {
            return "uploads";
        }
        if (isUnder(path, ApiRoutes.MEDIA_TASKS)) {
            return "media";
        }
        if (isUnder(path, ApiRoutes.CANVASES)) {
            return "canvas";
        }
        if (isUnder(path, ApiRoutes.ASSETS)) {
            return "assets";
        }
        if (isUnder(path, ApiRoutes.USERS)) {
            return "users";
        }
        if (isUnder(path, ApiRoutes.ROLES) || path.equals(ApiRoutes.PERMISSIONS)) {
            return "roles";
        }
        if (isUnder(path, ApiRoutes.CHANNELS)) {
            return "channels";
        }
        if (isUnder(path, ApiRoutes.PLUGINS)) {
            return "plugins";
        }
        if (isUnder(path, ApiRoutes.PROTOCOLS)) {
            return "protocols";
        }
        if (isUnder(path, ApiRoutes.BILLING)) {
            return "billing";
        }
        return null;
    }

    private static boolean isUnder(String path, String prefix) {
        return path.equals(prefix) || path.startsWith(prefix + "/");
    }

    private static String subjectOf(HttpServletRequest request) {
        Principal principal = request.getUserPrincipal();
        if (principal != null && principal.getName() != null && !principal.getName().isBlank()) {
            return "user:" + principal.getName();
        }
        String remoteAddress = request.getRemoteAddr();
        return "ip:" + (remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress);
    }
}
