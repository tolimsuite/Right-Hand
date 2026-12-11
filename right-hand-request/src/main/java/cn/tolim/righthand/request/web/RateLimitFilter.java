package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.web.ApiResponse;
import cn.tolim.righthand.ops.SlidingWindowRateLimiter;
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

// Ported from zhush-boot4-ai-parent: the gateway chain applies the rate limit before quota checks.
@Component("rateLimitFilter")
@Order(Ordered.LOWEST_PRECEDENCE)
public class RateLimitFilter extends OncePerRequestFilter {

    private static final String POST = "POST";

    private final SlidingWindowRateLimiter rateLimiter;
    private final ObjectMapper objectMapper;

    public RateLimitFilter(SlidingWindowRateLimiter rateLimiter, ObjectMapper objectMapper) {
        this.rateLimiter = rateLimiter;
        this.objectMapper = objectMapper;
    }

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (requiresLimit(request) && !rateLimiter.tryAcquire(clientKey(request))) {
            response.setStatus(CommunalErrorCode.RATE_LIMITED.httpStatus().code());
            response.setContentType(MediaType.APPLICATION_JSON_VALUE);
            response.setCharacterEncoding(StandardCharsets.UTF_8.name());
            objectMapper.writeValue(response.getOutputStream(),
                    ApiResponse.failure(CommunalErrorCode.RATE_LIMITED));
            return;
        }
        filterChain.doFilter(request, response);
    }

    private static boolean requiresLimit(HttpServletRequest request) {
        if (!POST.equals(request.getMethod())) {
            return false;
        }
        String path = request.getRequestURI();
        return path.equals(ApiRoutes.TASKS) || path.startsWith(ApiRoutes.TASKS + "/");
    }

    private static String clientKey(HttpServletRequest request) {
        String remoteAddress = request.getRemoteAddr();
        return remoteAddress == null || remoteAddress.isBlank() ? "unknown" : remoteAddress;
    }
}
