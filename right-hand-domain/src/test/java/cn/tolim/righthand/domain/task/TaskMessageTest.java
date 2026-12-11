package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskMessageTest {

    @Test
    void buildsMessageWithReceiptHandleAndTaskId() {
        Id taskId = Id.generate();
        TaskMessage message = new TaskMessage("1700000000000-0", taskId);
        assertEquals("1700000000000-0", message.receiptHandle());
        assertEquals(taskId, message.taskId());
        assertEquals(message, new TaskMessage("1700000000000-0", taskId));
        assertEquals(message.hashCode(), new TaskMessage("1700000000000-0", taskId).hashCode());
        assertFalse(message.toString().isBlank());
    }

    @Test
    void rejectsInvalidMessages() {
        assertThrows(BizException.class, () -> new TaskMessage(" ", Id.generate()));
        assertThrows(BizException.class, () -> new TaskMessage("1700000000000-0", null));
    }
}
