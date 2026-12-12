package cn.tolim.righthand.task.approval;

import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;

import java.util.ArrayList;
import java.util.List;

final class RecordingNotificationPublisher implements NotificationPublisher {

    final List<PermissionNotification> permissionNotifications = new ArrayList<>();
    final List<NotificationDraft> broadcasts = new ArrayList<>();
    final List<NotificationDraft> userNotifications = new ArrayList<>();

    @Override
    public void notifyUser(String recipientSub, NotificationDraft draft) {
        userNotifications.add(draft);
    }

    @Override
    public void notifyPermission(String permissionCode, NotificationDraft draft) {
        permissionNotifications.add(new PermissionNotification(permissionCode, draft));
    }

    @Override
    public void broadcast(NotificationDraft draft) {
        broadcasts.add(draft);
    }

    record PermissionNotification(String permissionCode, NotificationDraft draft) {
    }
}
