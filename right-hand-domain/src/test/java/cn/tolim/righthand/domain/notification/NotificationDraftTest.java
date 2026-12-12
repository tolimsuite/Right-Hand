package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NotificationDraftTest {

    @Test
    void acceptsATitledBodyWithoutAReference() {
        NotificationDraft draft = new NotificationDraft(NotificationType.ANNOUNCEMENT, "Title", "Body", null, null);

        assertEquals(NotificationType.ANNOUNCEMENT, draft.type());
        assertNull(draft.refType());
    }

    @Test
    void acceptsAPairedReference() {
        NotificationDraft draft = new NotificationDraft(NotificationType.APPROVAL_REQUESTED, "Title", "Body",
                "task", "task-1");

        assertEquals("task", draft.refType());
        assertEquals("task-1", draft.refId());
    }

    @Test
    void rejectsAMissingTypeOrBlankText() {
        assertThrows(BizException.class, () -> new NotificationDraft(null, "Title", "Body", null, null));
        assertThrows(BizException.class, () -> new NotificationDraft(NotificationType.ANNOUNCEMENT, " ", "Body",
                null, null));
        assertThrows(BizException.class, () -> new NotificationDraft(NotificationType.ANNOUNCEMENT, "Title", " ",
                null, null));
        assertThrows(BizException.class, () -> new NotificationDraft(NotificationType.ANNOUNCEMENT,
                "t".repeat(201), "Body", null, null));
        assertThrows(BizException.class, () -> new NotificationDraft(NotificationType.ANNOUNCEMENT, "Title",
                "b".repeat(4001), null, null));
    }

    @Test
    void rejectsAHalfReference() {
        BizException exception = assertThrows(BizException.class, () -> new NotificationDraft(
                NotificationType.ANNOUNCEMENT, "Title", "Body", "task", " "));

        assertEquals("reference", exception.arguments().get(0));
    }
}
