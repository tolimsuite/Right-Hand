package cn.tolim.righthand.application.core.assistant.realtime;

import static cn.tolim.righthand.support.constant.RightHandConstants.API_PATH;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRealtimeRequests;
import cn.tolim.righthand.application.core.assistant.vo.AssistantRealtimeViews;
import java.util.function.Consumer;

public interface AssistantRealtimeService {
    AssistantRealtimeViews.Ticket createTicket(Long userId, AssistantRealtimeRequests.Ticket request);

    ConnectionView consumeTicket(String ticket, String clientIp, Consumer<String> outbound);

    default ConnectionView consumeTicket(
            String ticket, String clientIp, Consumer<String> outbound, String endpointPath) {
        if (!(API_PATH + "/ws/canvas/assistant").equals(endpointPath))
            throw new IllegalArgumentException("Realtime endpoint unavailable");
        return consumeTicket(ticket, clientIp, outbound);
    }

    HeartbeatView heartbeat(String connectionId, Long acknowledgedSeq);

    void closeConnection(String connectionId, String reason);

    record ConnectionView(String connectionId, Long sessionId, Long userId, long afterSeq, long lastEventSeq) {}

    record HeartbeatView(Long sessionId, long lastEventSeq) {}
}
