package cn.tolim.righthand.request.config;

import cn.tolim.righthand.communal.web.InternalAuth;
import jakarta.servlet.FilterChain;
import jakarta.servlet.ServletException;
import jakarta.servlet.http.HttpServletRequest;
import jakarta.servlet.http.HttpServletResponse;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.boot.web.servlet.FilterRegistrationBean;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.Ordered;
import org.springframework.web.filter.OncePerRequestFilter;

import java.io.IOException;
import java.nio.charset.StandardCharsets;
import java.security.MessageDigest;

// Prometheus scrapes bypass the login wall, so the servlet layer requires the shared internal token.
@Configuration(proxyBeanMethods = false)
public class MetricsAccessConfiguration {

    static final String PROMETHEUS_PATH = "/actuator/prometheus";

    private static final Logger log = LoggerFactory.getLogger(MetricsAccessConfiguration.class);
    private static final String BEARER_PREFIX = "Bearer ";

    @Bean
    public FilterRegistrationBean<TokenGatedPrometheusFilter> prometheusTokenFilter(
            @Value("${right-hand.internal.token:}") String token) {
        if (token == null || token.isBlank()) {
            log.warn("internal token is not configured; prometheus scrapes are rejected until it is set");
        }
        FilterRegistrationBean<TokenGatedPrometheusFilter> registration =
                new FilterRegistrationBean<>(new TokenGatedPrometheusFilter(token == null ? "" : token.strip()));
        registration.addUrlPatterns(PROMETHEUS_PATH);
        registration.setOrder(Ordered.HIGHEST_PRECEDENCE);
        return registration;
    }

    static final class TokenGatedPrometheusFilter extends OncePerRequestFilter {

        private final byte[] token;

        TokenGatedPrometheusFilter(String token) {
            this.token = token.getBytes(StandardCharsets.UTF_8);
        }

        @Override
        protected boolean shouldNotFilter(HttpServletRequest request) {
            return !PROMETHEUS_PATH.equals(request.getRequestURI());
        }

        @Override
        protected void doFilterInternal(HttpServletRequest request, HttpServletResponse response,
                                        FilterChain filterChain) throws ServletException, IOException {
            if (!tokenMatches(request)) {
                response.setStatus(HttpServletResponse.SC_UNAUTHORIZED);
                return;
            }
            filterChain.doFilter(request, response);
        }

        private boolean tokenMatches(HttpServletRequest request) {
            if (token.length == 0) {
                return false;
            }
            String supplied = request.getHeader(InternalAuth.TOKEN_HEADER);
            if (supplied == null) {
                String authorization = request.getHeader("Authorization");
                supplied = authorization != null && authorization.startsWith(BEARER_PREFIX)
                        ? authorization.substring(BEARER_PREFIX.length())
                        : null;
            }
            return supplied != null
                    && MessageDigest.isEqual(token, supplied.getBytes(StandardCharsets.UTF_8));
        }
    }
}
