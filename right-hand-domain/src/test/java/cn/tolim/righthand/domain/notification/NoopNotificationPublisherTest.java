package cn.tolim.righthand.domain.notification;

import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertNotNull;

class NoopNotificationPublisherTest {

    @Test
    void everyNotificationCallIsSilentlyIgnored() {
        NotificationPublisher publisher = NotificationPublisher.none();
        NotificationDraft draft = new NotificationDraft(NotificationType.ANNOUNCEMENT, "Title", "Body", null, null);

        publisher.notifyUser("sub-1", draft);
        publisher.notifyPermission("approval.admin", draft);
        publisher.broadcast(draft);

        assertNotNull(publisher);
    }
}
