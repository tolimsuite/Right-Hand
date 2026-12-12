package cn.tolim.righthand.portal.config;

import cn.tolim.righthand.communal.web.ApiPaths;
import cn.tolim.righthand.domain.audit.AuditRepository;
import cn.tolim.righthand.domain.identity.LocalIdentityService;
import cn.tolim.righthand.domain.identity.PermissionCodes;
import cn.tolim.righthand.domain.identity.UserRepository;
import cn.tolim.righthand.request.web.ApiRoutes;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import org.springframework.security.web.authentication.SimpleUrlAuthenticationFailureHandler;
import org.springframework.security.web.servlet.util.matcher.PathPatternRequestMatcher;

import java.time.Clock;
import java.time.Duration;

@Configuration(proxyBeanMethods = false)
@EnableWebSecurity
public class PortalSecurityConfiguration {

    private static final String REGISTRATION_ID = "portal";
    private static final String SESSION_COOKIE = "SESSION";
    private static final String APPROVALS = ApiRoutes.V1 + "/approvals";
    private static final String LOGIN_FAILURE_URL = "/login?error";

    @Bean
    public SecurityFilterChain securityFilterChain(HttpSecurity http,
                                                   OAuth2UserService<OidcUserRequest, OidcUser> identityOidcUserService,
                                                   SecurityResponses securityResponses,
                                                   LoginAudits loginAudits,
                                                   UserRepository userRepository,
                                                   @Value("${right-hand.security.account-status-cache:30s}")
                                                   Duration accountStatusCacheTtl) throws Exception {
        AccountStatusFilter accountStatusFilter = new AccountStatusFilter(userRepository, securityResponses,
                Clock.systemUTC(), accountStatusCacheTtl);
        http
                .csrf(csrf -> csrf.spa())
                .addFilterAfter(accountStatusFilter, AuthorizationFilter.class)
                .authorizeHttpRequests(authorize -> authorize
                        .requestMatchers("/health", "/actuator/health", "/actuator/health/**", "/actuator/info",
                                "/actuator/prometheus",
                                "/v3/api-docs/**", "/swagger-ui/**", "/swagger-ui.html", "/error",
                                "/oauth2/**", "/login/**").permitAll()
                        .requestMatchers(HttpMethod.GET, ApiRoutes.SHARES + "/*").permitAll()
                        .requestMatchers(HttpMethod.GET, ApiRoutes.ASSETS + "/*/content").permitAll()
                        .requestMatchers(HttpMethod.HEAD, ApiRoutes.ASSETS + "/*/content").permitAll()
                        .requestMatchers("/actuator/**").hasAuthority(PermissionCodes.MGT_ACCESS)
                        .requestMatchers(APPROVALS, APPROVALS + "/**").hasAuthority(PermissionCodes.APPROVAL_ADMIN)
                        .requestMatchers(ApiRoutes.V1 + "/**").authenticated()
                        .anyRequest().denyAll())
                .exceptionHandling(exceptionHandling -> exceptionHandling
                        .authenticationEntryPoint(entryPoint(securityResponses))
                        .accessDeniedHandler(securityResponses))
                .oauth2Login(oauth2 -> oauth2
                        .userInfoEndpoint(userInfo -> userInfo.oidcUserService(identityOidcUserService))
                        .successHandler(loginAudits)
                        .failureHandler(loginAudits))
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
    public LoginAudits loginAudits(LoginRedirects loginRedirects, AuditRepository auditRepository) {
        return new LoginAudits(loginRedirects, new SimpleUrlAuthenticationFailureHandler(LOGIN_FAILURE_URL),
                auditRepository, Clock.systemUTC());
    }

    @Bean
    public OAuth2UserService<OidcUserRequest, OidcUser> identityOidcUserService(
            LocalIdentityService localIdentityService) {
        return new IdentityOidcUserService(localIdentityService, Clock.systemUTC());
    }

    private static AuthenticationEntryPoint entryPoint(SecurityResponses securityResponses) {
        return DelegatingAuthenticationEntryPoint.builder()
                .addEntryPointFor(securityResponses,
                        PathPatternRequestMatcher.pathPattern(null, ApiPaths.PREFIX + "/**"))
                .defaultEntryPoint(new LoginUrlAuthenticationEntryPoint("/oauth2/authorization/" + REGISTRATION_ID))
                .build();
    }
}
