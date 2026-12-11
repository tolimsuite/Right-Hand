package cn.tolim.righthand.domain.task;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class TaskStatusSummaryTest {

    @Test
    void acceptsCountsThatAddUpToTheTotal() {
        TaskStatusSummary summary = new TaskStatusSummary(1, 2, 3, 4, 5, 6, 21);

        assertEquals(1, summary.pending());
        assertEquals(2, summary.running());
        assertEquals(3, summary.retrying());
        assertEquals(4, summary.succeeded());
        assertEquals(5, summary.failed());
        assertEquals(6, summary.cancelled());
        assertEquals(21, summary.total());
        assertEquals(new TaskStatusSummary(1, 2, 3, 4, 5, 6, 21), summary);
        assertEquals(new TaskStatusSummary(1, 2, 3, 4, 5, 6, 21).hashCode(), summary.hashCode());
    }

    @Test
    void acceptsAnEmptySummary() {
        assertEquals(0, new TaskStatusSummary(0, 0, 0, 0, 0, 0, 0).total());
    }

    @Test
    void rejectsATotalThatDoesNotMatchTheStatusCounts() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new TaskStatusSummary(1, 0, 0, 0, 0, 0, 0)).errorCode());
    }

    @Test
    void rejectsNegativeCounts() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> new TaskStatusSummary(-1, 0, 0, 0, 0, 0, -1)).errorCode());
    }
}
