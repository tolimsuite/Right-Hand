package cn.tolim.righthand.infra.notification;

import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.notification.NotificationDraft;
import cn.tolim.righthand.domain.notification.NotificationPublisher;
import cn.tolim.righthand.domain.notification.NotificationService;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;

public final class ResilientNotificationPublisher implements NotificationPublisher {

    private static final Logger log = LoggerFactory.getLogger(ResilientNotificationPublisher.class);

    private final NotificationService notifications;

    public ResilientNotificationPublisher(NotificationService notifications) {
        this.notifications = Validate.notNull(notifications, "notifications");
    }

    @Override
    public void notifyUser(String recipientSub, NotificationDraft draft) {
        try {
            notifications.notifyUser(recipientSub, draft);
        } catch (RuntimeException exception) {
            logFailure(draft, exception);
        }
    }

    @Override
    public void notifyPermission(String permissionCode, NotificationDraft draft) {
        try {
            notifications.notifyPermission(permissionCode, draft);
        } catch (RuntimeException exception) {
            logFailure(draft, exception);
        }
    }

    @Override
    public void broadcast(NotificationDraft draft) {
        try {
            notifications.broadcast(draft);
        } catch (RuntimeException exception) {
            logFailure(draft, exception);
        }
    }

    // Notifications are a side effect of the business action, so a delivery failure must not fail the action.
    private static void logFailure(NotificationDraft draft, RuntimeException exception) {
        log.warn("notification delivery failed type={} refType={}", draft == null ? null : draft.type(),
                draft == null ? null : draft.refType(), exception);
    }
}
