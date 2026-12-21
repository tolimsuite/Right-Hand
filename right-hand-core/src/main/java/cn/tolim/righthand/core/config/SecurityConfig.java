package cn.tolim.righthand.core.config;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.communal.constant.Constants;
import cn.tolim.righthand.communal.core.domain.model.LoginUser;
import cn.tolim.righthand.core.config.properties.PermitAllUrlProperties;
import cn.tolim.righthand.core.security.filter.JwtAuthenticationTokenFilter;
import cn.tolim.righthand.core.security.handle.AuthenticationEntryPointImpl;
import cn.tolim.righthand.core.security.handle.LogoutSuccessHandlerImpl;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.http.HttpMethod;
import org.springframework.security.authentication.AuthenticationManager;
import org.springframework.security.authorization.AuthorizationDecision;
import org.springframework.security.config.annotation.authentication.configuration.AuthenticationConfiguration;
import org.springframework.security.config.annotation.method.configuration.EnableMethodSecurity;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.crypto.bcrypt.BCryptPasswordEncoder;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.security.web.authentication.UsernamePasswordAuthenticationFilter;
import org.springframework.security.web.authentication.logout.LogoutFilter;
import org.springframework.web.filter.CorsFilter;

@EnableMethodSecurity(prePostEnabled = true, securedEnabled = true)
@Configuration
public class SecurityConfig {
    @Autowired
    private AuthenticationEntryPointImpl unauthorizedHandler;

    @Autowired
    private LogoutSuccessHandlerImpl logoutSuccessHandler;

    @Autowired
    private JwtAuthenticationTokenFilter authenticationTokenFilter;

    @Autowired
    private CorsFilter corsFilter;

    @Autowired
    private PermitAllUrlProperties permitAllUrl;

    @Bean
    public AuthenticationManager authenticationManager(AuthenticationConfiguration authenticationConfiguration)
            throws Exception {
        return authenticationConfiguration.getAuthenticationManager();
    }

    @Bean
    protected SecurityFilterChain filterChain(HttpSecurity httpSecurity) throws Exception {
        return httpSecurity
                .csrf(csrf -> csrf.disable())
                .headers((headersCustomizer) -> {
                    headersCustomizer
                            .cacheControl(cache -> cache.disable())
                            .frameOptions(options -> options.sameOrigin());
                })
                .exceptionHandling(exception -> exception.authenticationEntryPoint(unauthorizedHandler))
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests((requests) -> {
                    requests.requestMatchers(
                                    "/druid/**",
                                    "/actuator/**",
                                    "/swagger-ui.html",
                                    "/swagger-ui/**",
                                    "/v3/api-docs/**")
                            .access((authentication, context) -> new AuthorizationDecision(
                                    authentication.get().getPrincipal() instanceof LoginUser user
                                            && user.getPermissions() != null
                                            && user.getPermissions().contains(Constants.ALL_PERMISSION)));
                    permitAllUrl
                            .getUrls()
                            .forEach(url -> requests.requestMatchers(url).permitAll());
                    requests.requestMatchers(API_PATH + "/auth/brainid/login", API_PATH + "/auth/brainid/callback")
                            .permitAll()
                            .requestMatchers(API_PATH + "/auth/crypto/public-key")
                            .permitAll()
                            .requestMatchers(API_PATH + "/ws/notification")
                            .permitAll()
                            .requestMatchers(HttpMethod.GET, API_PATH + "/ws/canvas", API_PATH + "/ws/canvas/assistant")
                            .permitAll()
                            .requestMatchers(HttpMethod.GET, API_PATH + "/user/studio/director/virtual-camera/ws")
                            .permitAll()
                            .requestMatchers(
                                    HttpMethod.GET,
                                    "/",
                                    "/*.html",
                                    "/**.html",
                                    "/**.css",
                                    "/**.js",
                                    "/profile/**",
                                    "/brand-icons/**",
                                    "/default-avatars/**")
                            .permitAll()
                            .requestMatchers(HttpMethod.HEAD, "/profile/**", "/brand-icons/**", "/default-avatars/**")
                            .permitAll()
                            .anyRequest()
                            .authenticated();
                })
                .logout(logout -> logout.logoutUrl(API_PATH + "/logout").logoutSuccessHandler(logoutSuccessHandler))
                .addFilterBefore(authenticationTokenFilter, UsernamePasswordAuthenticationFilter.class)
                .addFilterBefore(corsFilter, JwtAuthenticationTokenFilter.class)
                .addFilterBefore(corsFilter, LogoutFilter.class)
                .build();
    }

    @Bean
    public BCryptPasswordEncoder bCryptPasswordEncoder() {
        return new BCryptPasswordEncoder();
    }
}
