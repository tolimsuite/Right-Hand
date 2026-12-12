package cn.tolim.righthand.domain.notification;

enum NoopNotificationPublisher implements NotificationPublisher {

    INSTANCE;

    @Override
    public void notifyUser(String recipientSub, NotificationDraft draft) {
    }

    @Override
    public void notifyPermission(String permissionCode, NotificationDraft draft) {
    }

    @Override
    public void broadcast(NotificationDraft draft) {
    }
}
