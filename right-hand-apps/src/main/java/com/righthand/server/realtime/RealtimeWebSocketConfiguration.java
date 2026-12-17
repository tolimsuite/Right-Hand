package com.righthand.server.realtime;

import com.righthand.realtime.RealtimeTicketService;
import org.springframework.context.annotation.Configuration;
import org.springframework.web.socket.config.annotation.EnableWebSocket;
import org.springframework.web.socket.config.annotation.WebSocketConfigurer;
import org.springframework.web.socket.config.annotation.WebSocketHandlerRegistry;

@Configuration(proxyBeanMethods = false)
@EnableWebSocket
public class RealtimeWebSocketConfiguration implements WebSocketConfigurer {
    public static final String ENDPOINT_PATH = "/ws/realtime";

    private final RealtimeWebSocketHandler handler;
    private final RealtimeTicketService ticketService;

    public RealtimeWebSocketConfiguration(
            RealtimeWebSocketHandler handler,
            RealtimeTicketService ticketService) {
        this.handler = handler;
        this.ticketService = ticketService;
    }

    @Override
    public void registerWebSocketHandlers(WebSocketHandlerRegistry registry) {
        registry.addHandler(handler, ENDPOINT_PATH)
                .addInterceptors(new RealtimeHandshakeInterceptor(ticketService));
    }
}
