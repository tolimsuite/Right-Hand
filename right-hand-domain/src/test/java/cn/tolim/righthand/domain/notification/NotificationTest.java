package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class NotificationTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Test
    void aPersonalNotificationNamesItsRecipient() {
        Notification notification = notification("sub-1", "task", "task-1");

        assertFalse(notification.broadcast());
        assertEquals("sub-1", notification.recipientSub());
        assertNull(notification.readAt());
    }

    @Test
    void aNotificationWithoutARecipientIsABroadcast() {
        Notification notification = notification(null, null, null);

        assertTrue(notification.broadcast());
    }

    @Test
    void rejectsAnIncompleteIdentityAndBlankContent() {
        assertThrows(BizException.class, () -> new Notification(null, "sub-1", NotificationType.ANNOUNCEMENT,
                "Title", "Body", null, null, null, NOW));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1", null,
                "Title", "Body", null, null, null, NOW));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, " ", "Body", null, null, null, NOW));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, "Title", "", null, null, null, NOW));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, "Title", "Body", null, null, null, null));
    }

    @Test
    void rejectsAnUnpairedOrOversizedReference() {
        BizException missingId = assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, "Title", "Body", "task", null, null, NOW));
        assertTrue(missingId.arguments().contains("reference"));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, "Title", "Body", null, "task-1", null, NOW));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, "Title", "Body", "t".repeat(33), "task-1", null, NOW));
        assertThrows(BizException.class, () -> new Notification(Id.generate(), "sub-1",
                NotificationType.ANNOUNCEMENT, "Title", "Body", "task", "t".repeat(65), null, NOW));
    }

    private static Notification notification(String recipientSub, String refType, String refId) {
        return new Notification(Id.generate(), recipientSub, NotificationType.ANNOUNCEMENT, "Announcement",
                "Body text", refType, refId, null, NOW);
    }
}
