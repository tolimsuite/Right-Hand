package cn.tolim.righthand.application.core.notification.service;

import cn.tolim.righthand.application.core.notification.vo.NotificationViews;
import java.util.function.Consumer;

public interface NotificationRealtimeService {
    String signalChannel();

    NotificationViews.Ticket createTicket(Long userId, String loginToken, String knownStateVersion);

    ConnectionView consumeTicket(String ticket, Consumer<String> outbound);

    boolean heartbeat(String connectionId);

    void closeConnection(String connectionId);

    void publishNotificationChanged(Long notificationId, String eventType);

    void publishUserStateChanged(Long userId);

    void acceptClusterSignal(String payload);

    void synchronizeOnlineUsers();

    void cleanupIdleConnections();

    record ConnectionView(String connectionId, Long userId) {}
}
