package cn.tolim.righthand.domain.notification;

public interface NotificationPublisher {

    void notifyUser(String recipientSub, NotificationDraft draft);

    void notifyPermission(String permissionCode, NotificationDraft draft);

    void broadcast(NotificationDraft draft);

    static NotificationPublisher none() {
        return NoopNotificationPublisher.INSTANCE;
    }
}
