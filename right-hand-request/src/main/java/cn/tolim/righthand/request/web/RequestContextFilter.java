package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.logging.LogFields;
import cn.tolim.righthand.communal.web.RequestContext;
import cn.tolim.righthand.communal.web.RequestContextHolder;
import cn.tolim.righthand.communal.web.TraceHeaders;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.MDC;
import org.springframework.stereotype.Component;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.util.UUID;
import java.util.regex.Pattern;

@Component("traceContextFilter")
public class RequestContextFilter extends OncePerRequestFilter {

    public static final String REQUEST_ID_HEADER = TraceHeaders.REQUEST_ID;
    public static final String TRACE_ID_HEADER = TraceHeaders.TRACE_ID;

    private static final Pattern TRACE_ID_PATTERN = Pattern.compile("^[A-Za-z0-9._-]{1,128}$");

    @Override
    protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response, FilterChain filterChain)
            throws ServletException, IOException {
        if (RequestContextHolder.currentOrEmpty().isPresent()) {
            filterChain.doFilter(request, response);
            return;
        }
        String traceId = traceId(request);
        RequestContextHolder.open(RequestContext.of(traceId));
        MDC.put(LogFields.TRACE_ID, traceId);
        response.setHeader(TRACE_ID_HEADER, traceId);
        try {
            filterChain.doFilter(request, response);
        } finally {
            MDC.remove(LogFields.TRACE_ID);
            RequestContextHolder.clear();
        }
    }

    private static String traceId(HttpServletRequest request) {
        String requestId = validOrNull(request.getHeader(REQUEST_ID_HEADER));
        if (requestId != null) {
            return requestId;
        }
        String traceId = validOrNull(request.getHeader(TRACE_ID_HEADER));
        return traceId == null ? UUID.randomUUID().toString() : traceId;
    }

    private static String validOrNull(String candidate) {
        return candidate != null && TRACE_ID_PATTERN.matcher(candidate).matches() ? candidate : null;
    }
}
