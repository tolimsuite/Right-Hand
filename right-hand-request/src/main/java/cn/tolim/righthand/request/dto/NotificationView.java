package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.notification.Notification;

public record NotificationView(String notificationId, String recipientSub, boolean broadcast, String type, String title,
                               String body, String refType, String refId, String readAt, String createdAt) {

    public static NotificationView of(Notification notification) {
        return new NotificationView(notification.notificationId().value(), notification.recipientSub(),
                notification.broadcast(), notification.type().name(), notification.title(), notification.body(),
                notification.refType(), notification.refId(),
                notification.readAt() == null ? null : notification.readAt().toString(),
                notification.createdAt().toString());
    }
}
