package com.righthand.core.security;

import com.righthand.core.web.ApiErrorResponseWriter;
import com.righthand.core.web.TraceContext;
import java.util.List;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.http.HttpStatus;
import org.springframework.security.config.Customizer;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.AccessDeniedHandler;
import tools.jackson.databind.ObjectMapper;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
@EnableMethodSecurity
public class SecurityConfiguration {
    @Bean
    public SecurityFilterChain securityFilterChain(
            HttpSecurity http,
            ObjectProvider<JwtPrincipalConverter> converterProvider,
            ObjectMapper objectMapper,
            @Value("${right-hand.identity.browser.enabled:false}") boolean browserLoginEnabled) throws Exception {
        AuthenticationEntryPoint authenticationEntryPoint = (request, response, exception) ->
                ApiErrorResponseWriter.write(response, objectMapper, HttpStatus.UNAUTHORIZED,
                        "UNAUTHORIZED", "Authentication is required.",
                        TraceContext.traceId(request), List.of());
        AccessDeniedHandler accessDeniedHandler = (request, response, exception) ->
                ApiErrorResponseWriter.write(response, objectMapper, HttpStatus.FORBIDDEN,
                        "FORBIDDEN", "You do not have permission to perform this action.",
                        TraceContext.traceId(request), List.of());

        http.csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(authorize -> {
                    authorize.requestMatchers("/actuator/health", "/actuator/info", "/error",
                            "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/ws/**").permitAll();
                    if (browserLoginEnabled) {
                        authorize.requestMatchers(HttpMethod.POST,
                                "/api/v1/auth/browser/authorization-requests").permitAll();
                        authorize.requestMatchers(HttpMethod.GET,
                                "/api/v1/auth/browser/callback").permitAll();
                    }
                    authorize.anyRequest().authenticated();
                })
                .exceptionHandling(exceptions -> exceptions
                        .authenticationEntryPoint(authenticationEntryPoint)
                        .accessDeniedHandler(accessDeniedHandler))
                .oauth2ResourceServer(oauth2 -> {
                    oauth2.authenticationEntryPoint(authenticationEntryPoint)
                            .accessDeniedHandler(accessDeniedHandler);
                    JwtPrincipalConverter converter = converterProvider.getIfAvailable();
                    if (converter == null) {
                        oauth2.jwt(Customizer.withDefaults());
                    } else {
                        oauth2.jwt(jwt -> jwt.jwtAuthenticationConverter(converter));
                    }
                });
        return http.build();
    }
}
