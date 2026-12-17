package com.righthand.apps.realtime;

import com.righthand.realtime.service.ticket.RealtimeTicket;
import com.righthand.realtime.service.ticket.RealtimeTicketService;
import java.util.Map;
import org.springframework.http.HttpStatus;
import org.springframework.http.server.ServerHttpRequest;
import org.springframework.http.server.ServerHttpResponse;
import org.springframework.util.MultiValueMap;
import org.springframework.web.socket.WebSocketHandler;
import org.springframework.web.socket.server.HandshakeInterceptor;
import org.springframework.web.util.UriComponentsBuilder;

public class RealtimeHandshakeInterceptor implements HandshakeInterceptor {
    public static final String CHANNEL_ATTRIBUTE = RealtimeHandshakeInterceptor.class.getName() + ".channel";
    public static final String TICKET_EXPIRES_AT_ATTRIBUTE =
            RealtimeHandshakeInterceptor.class.getName() + ".ticketExpiresAt";
    public static final String AFTER_SEQ_ATTRIBUTE = RealtimeHandshakeInterceptor.class.getName() + ".afterSeq";

    private final RealtimeTicketService ticketService;

    public RealtimeHandshakeInterceptor(RealtimeTicketService ticketService) {
        this.ticketService = ticketService;
    }

    @Override
    public boolean beforeHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Map<String, Object> attributes) {
        MultiValueMap<String, String> queryParams = UriComponentsBuilder.fromUri(request.getURI())
                .build()
                .getQueryParams();
        String ticket = queryParams.getFirst("ticket");
        if (ticket == null || ticket.isBlank()) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        RealtimeTicket consumed = ticketService.consume(ticket).orElse(null);
        if (consumed == null) {
            response.setStatusCode(HttpStatus.UNAUTHORIZED);
            return false;
        }
        String afterSeqValue = queryParams.getFirst("afterSeq");
        Long afterSeq = null;
        if (afterSeqValue != null) {
            try {
                afterSeq = Long.parseLong(afterSeqValue.trim());
            } catch (NumberFormatException exception) {
                response.setStatusCode(HttpStatus.BAD_REQUEST);
                return false;
            }
            if (afterSeq < 0) {
                response.setStatusCode(HttpStatus.BAD_REQUEST);
                return false;
            }
        }
        attributes.put(CHANNEL_ATTRIBUTE, consumed.channel());
        attributes.put(TICKET_EXPIRES_AT_ATTRIBUTE, consumed.expiresAt());
        if (afterSeq != null) {
            attributes.put(AFTER_SEQ_ATTRIBUTE, afterSeq);
        }
        return true;
    }

    @Override
    public void afterHandshake(
            ServerHttpRequest request,
            ServerHttpResponse response,
            WebSocketHandler wsHandler,
            Exception exception) {
    }
}
