package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record Notification(Id notificationId, String recipientSub, NotificationType type, String title, String body,
                           String refType, String refId, Instant readAt, Instant createdAt) {

    public Notification {
        Validate.notNull(notificationId, "notificationId");
        Validate.notNull(type, "type");
        Validate.notBlank(title, "title");
        Validate.lengthBetween(title, "title", 1, NotificationDraft.TITLE_MAX_LENGTH);
        Validate.notBlank(body, "body");
        Validate.lengthBetween(body, "body", 1, NotificationDraft.BODY_MAX_LENGTH);
        NotificationDraft.validateReference(refType, refId);
        Validate.notNull(createdAt, "createdAt");
    }

    public boolean broadcast() {
        return recipientSub == null;
    }
}
