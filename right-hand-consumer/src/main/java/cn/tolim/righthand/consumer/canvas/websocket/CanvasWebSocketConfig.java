package cn.tolim.righthand.consumer.canvas.websocket;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.consumer.assistant.websocket.AssistantRealtimeWebSocketHandler;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration
@EnableWebSocket
@RequiredArgsConstructor
public class CanvasWebSocketConfig implements WebSocketConfigurer {
    private final CanvasWebSocketHandler handler;
    private final AssistantRealtimeWebSocketHandler assistantRealtimeHandler;

    @org.springframework.beans.factory.annotation.Autowired
    private cn.tolim.righthand.communal.integration.core.service.RealtimeOriginSettings realtimeOrigins;

    @Value("${canvas.websocket.allowed-origins:}")
    private String allowedOrigins;

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        var registration = registry.addHandler(handler, API_PATH + "/ws/canvas");

        registration
                .setAllowedOrigins("*")
                .addInterceptors(new cn.tolim.righthand.communal.realtime.DynamicOriginHandshakeInterceptor(
                        realtimeOrigins, allowedOrigins));
        var assistantRegistration = registry.addHandler(assistantRealtimeHandler, API_PATH + "/ws/canvas/assistant");
        assistantRegistration
                .setAllowedOrigins("*")
                .addInterceptors(new cn.tolim.righthand.communal.realtime.DynamicOriginHandshakeInterceptor(
                        realtimeOrigins, allowedOrigins));
    }
}
