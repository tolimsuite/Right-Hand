package cn.tolim.righthand.consumer.notification.websocket;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@RequiredArgsConstructor
public class NotificationWebSocketConfig implements WebSocketConfigurer {
    private final NotificationWebSocketHandler handler;
    private final NotificationHandshakeInterceptor handshakeInterceptor;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.communal.integration.core.service.RealtimeOriginSettings realtimeOrigins;

    @Value("${notification.websocket.allowed-origins:${canvas.websocket.allowed-origins:}}")
    private String allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var registration =
                registry.addHandler(handler, API_PATH + "/ws/notification").addInterceptors(handshakeInterceptor);

        registration
                .setAllowedOrigins("*")
                .addInterceptors(new cn.tolim.righthand.communal.realtime.DynamicOriginHandshakeInterceptor(
                        realtimeOrigins, allowedOrigins));
    }
}
