package cn.tolim.righthand.consumer.previz;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import org.springframework.beans.factory.annotation.Qualifier;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;
import org.springframework.core.annotation.Order;
import org.springframework.security.config.annotation.web.builders.HttpSecurity;
import org.springframework.security.config.http.SessionCreationPolicy;
import org.springframework.security.web.SecurityFilterChain;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.config.annotation.*;

@Configuration
@EnableWebSocket
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public class PrevizRealtimeWebSocketConfig implements WebSocketConfigurer {
    private final WebSocketHandler handler;

    public PrevizRealtimeWebSocketConfig(@Qualifier("assistantRealtimeWebSocketHandler") WebSocketHandler handler) {
        this.handler = handler;
    }

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.communal.integration.core.service.RealtimeOriginSettings realtimeOrigins;

    @Value("${right-hand.previz.websocket.allowed-origins:}")
    private String allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var registration = registry.addHandler(handler, API_PATH + "/ws/previz/assistant");

        registration
                .setAllowedOrigins("*")
                .addInterceptors(new cn.tolim.righthand.communal.realtime.DynamicOriginHandshakeInterceptor(
                        realtimeOrigins, allowedOrigins));
    }

    @Bean
    @Order(5)
    public SecurityFilterChain previzRealtimeSecurity(HttpSecurity http) throws Exception {
        return http.securityMatcher(API_PATH + "/ws/previz/assistant")
                .csrf(csrf -> csrf.disable())
                .sessionManagement(session -> session.sessionCreationPolicy(SessionCreationPolicy.STATELESS))
                .authorizeHttpRequests(requests -> requests.anyRequest().permitAll())
                .build();
    }
}
