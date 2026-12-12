package cn.tolim.righthand.mgt.config;

import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.identity.SessionRevocation;
import cn.tolim.righthand.request.web.ApiRoutes;
import cn.tolim.righthand.request.web.AuditTrailFilter;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.annotation.web.configuration.EnableWebSecurity;
import org.springframework.security.oauth2.client.oidc.userinfo.OidcUserRequest;
import org.springframework.security.oauth2.client.userinfo.OAuth2UserService;
import org.springframework.security.oauth2.core.oidc.user.OidcUser;
import org.springframework.security.web.AuthenticationEntryPoint;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.access.intercept.AuthorizationFilter;
import org.springframework.security.web.authentication.DelegatingAuthenticationEntryPoint;
import org.springframework.security.web.authentication.LoginUrlAuthenticationEntryPoint;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;
import org.springframework.session.data.redis.RedisIndexedSessionRepository;

import java.time.Clock;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class MgtSecurityConfiguration {

    private static final String REGISTRATION_ID = "mgt";
    private static final String SESSION_COOKIE = "SESSION";
    private static final String AUDIT = ApiRoutes.V1 + "/audit";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   OAuth2UserService<OidcUserRequest, OidcUser> identityOidcUserService,
                                                   SecurityResponses securityResponses,
                                                   LoginRedirects loginRedirects,
                                                   AuditRepository auditRepository) throws Exception {
        http
                .csrf(csrf -> csrf.spa())
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/health", "/actuator/health", "/actuator/health/**", "/actuator/info",
                                "/actuator/prometheus",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error",
                                "/oauth2/**", "/login/**").permitAll()
                        .requestMatchers("/actuator/**").hasAuthority(PermissionCodes.MGT_ACCESS)
                        .requestMatchers(HttpMethod.GET, ApiRoutes.USERS, ApiRoutes.ROLES, ApiRoutes.PERMISSIONS)
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.IDENTITY_READ)
                        .requestMatchers(ApiRoutes.USERS + "/**")
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.IDENTITY_ADMIN)
                        .requestMatchers(ApiRoutes.BILLING + "/**")
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.BILLING_ADMIN)
                        .requestMatchers(AUDIT, AUDIT + "/**")
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.AUDIT_READ)
                        .requestMatchers(ApiRoutes.CHANNELS, ApiRoutes.CHANNELS + "/**")
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.CHANNEL_ADMIN)
                        .requestMatchers(ApiRoutes.PLUGINS, ApiRoutes.PLUGINS + "/**")
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.PLUGIN_ADMIN)
                        .requestMatchers(ApiRoutes.PROTOCOLS, ApiRoutes.PROTOCOLS + "/**")
                        .hasAllAuthorities(PermissionCodes.MGT_ACCESS, PermissionCodes.PROTOCOL_ADMIN)
                        .requestMatchers(ApiRoutes.V1 + "/**").hasAuthority(PermissionCodes.MGT_ACCESS)
                        .anyRequest().denyAll())
                .addFilterAfter(new AuditTrailFilter(auditRepository, Clock.systemUTC()), AuthorizationFilter.class)
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(entryPoint(securityResponses))
                        .accessDeniedHandler(securityResponses))
                .oauth2Login(oauth2 -> oauth2
                        .userInfoEndpoint(userInfo -> userInfo.oidcUserService(identityOidcUserService))
                        .successHandler(loginRedirects))
                .logout(logout -> logout
                        .logoutUrl(ApiRoutes.SESSION_LOGOUT)
                        .deleteCookies(SESSION_COOKIE)
                        .logoutSuccessHandler((request, response, authentication) -> response.setStatus(204)));
        return http.build();
    }

    @Bean
    public SecurityResponses securityResponses(ObjectMapper objectMapper) {
        return new SecurityResponses(objectMapper);
    }

    @Bean
    public LoginRedirects loginRedirects(
            @Value("${right-hand.security.login-success-path:}") String loginSuccessPath) {
        return new LoginRedirects(loginSuccessPath);
    }

    @Bean
    public OAuth2UserService<OidcUserRequest, OidcUser> identityOidcUserService(
            LocalIdentityService localIdentityService) {
        return new IdentityOidcUserService(localIdentityService, Clock.systemUTC());
    }

    @Bean
    public SessionRevocation sessionRevocation(ObjectProvider<RedisIndexedSessionRepository> sessionRepository) {
        RedisIndexedSessionRepository repository = sessionRepository.getIfAvailable();
        return repository == null ? SessionRevocation.none() : new SpringSessionRevocation(repository);
    }

    private static AuthenticationEntryPoint entryPoint(SecurityResponses securityResponses) {
        return DelegatingAuthenticationEntryPoint.builder()
                .addEntryPointFor(securityResponses,
                        PathPatternRequestMatcher.pathPattern(null, ApiPaths.PREFIX + "/**"))
                .defaultEntryPoint(new LoginUrlAuthenticationEntryPoint("/oauth2/authorization/" + REGISTRATION_ID))
                .build();
    }
}
