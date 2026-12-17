package com.righthand.core.configuration;

import com.righthand.core.web.ApiErrorResponseWriter;
import com.righthand.core.web.TraceContext;
import com.righthand.core.security.CsrfCookieFilter;
import com.righthand.core.security.SecurityAuthorities;
import com.righthand.support.ApiPaths;
import java.util.List;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpStatus;
import org.springframework.security.authentication.AnonymousAuthenticationToken;
import org.springframework.security.authentication.InsufficientAuthenticationException;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.core.Authentication;
import org.springframework.security.core.context.SecurityContextHolder;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import org.springframework.security.web.csrf.CookieCsrfTokenRepository;
import org.springframework.security.web.csrf.CsrfFilter;
import org.springframework.security.web.csrf.CsrfTokenRequestAttributeHandler;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {
    private static final String OIDC_LOGIN_START = "/oauth2/authorization/brainid";
    private static final String OIDC_LOGIN_CALLBACK = "/login/oauth2/code/brainid";

    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectMapper objectMapper) throws Exception {
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, exception) ->
                ApiErrorResponseWriter.write(response, objectMapper, HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED", "Authentication is required.",
                        TraceContext.traceId(request), List.of());
        AccessDeniedHandler accessDeniedHandler = (request, response, exception) -> {
            Authentication authentication = SecurityContextHolder.getContext().getAuthentication();
            if (authentication == null || !authentication.isAuthenticated()
                    || authentication instanceof AnonymousAuthenticationToken) {
                authenticationEntryPoint.commence(
                        request, response,
                        new InsufficientAuthenticationException("Authentication is required.", exception));
                return;
            }
            ApiErrorResponseWriter.write(response, objectMapper, HttpStatus.FORBIDDEN,
                    "FORBIDDEN", "You do not have permission to perform this action.",
                    TraceContext.traceId(request), List.of());
        };

        http.csrf(csrf -> csrf
                        .csrfTokenRepository(CookieCsrfTokenRepository.withHttpOnlyFalse())
                        .csrfTokenRequestHandler(new CsrfTokenRequestAttributeHandler()))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.IF_REQUIRED))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers("/actuator/health", "/actuator/info", "/error",
                            "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/ws/**").permitAll();
                    authorize.requestMatchers(OIDC_LOGIN_START, OIDC_LOGIN_CALLBACK).permitAll();
                    authorize.requestMatchers(
                            ApiPaths.API_PATH + "/mgt/**",
                            ApiPaths.API_PATH + "/assistant/mgt/**").hasAuthority(SecurityAuthorities.USER_TYPE_ADMIN);
                    authorize.anyRequest().authenticated();
                })
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .oauth2Login(oauth2 -> oauth2
                        .defaultSuccessUrl(ApiPaths.API_PATH + "/identity/me", true)
                        .failureHandler((request, response, exception) ->
                                ApiErrorResponseWriter.write(response, objectMapper, HttpStatus.UNAUTHORIZED,
                                        "OIDC_LOGIN_FAILED", "OIDC login could not be completed.",
                                        TraceContext.traceId(request), List.of())))
                .addFilterAfter(new CsrfCookieFilter(), CsrfFilter.class);
        return http.build();
    }
}
