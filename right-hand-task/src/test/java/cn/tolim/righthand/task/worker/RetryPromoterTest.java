package cn.tolim.righthand.task.worker;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import cn.tolim.righthand.domain.task.TaskMessage;
import cn.tolim.righthand.domain.task.TaskQueue;
import org.junit.jupiter.api.Test;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class RetryPromoterTest {

    private final RecordingScheduler scheduler = new RecordingScheduler();
    private final RecordingQueue queue = new RecordingQueue();

    @Test
    void enqueuesEveryDueTaskInOrder() {
        Id first = Id.generate();
        Id second = Id.generate();
        scheduler.due = List.of(first, second);
        RetryPromoter promoter = new RetryPromoter(scheduler, queue);

        List<Id> promoted = promoter.promote(5);

        assertEquals(List.of(first, second), promoted);
        assertEquals(List.of(first, second), queue.enqueued);
        assertEquals(5, scheduler.lastLimit);
    }

    @Test
    void returnsAnEmptyListWithoutDueTasks() {
        RetryPromoter promoter = new RetryPromoter(scheduler, queue);

        assertTrue(promoter.promote(5).isEmpty());
        assertEquals(List.of(), queue.enqueued);
    }

    @Test
    void rejectsMissingCollaborators() {
        assertThrows(BizException.class, () -> new RetryPromoter(null, queue));
        assertThrows(BizException.class, () -> new RetryPromoter(scheduler, null));
    }

    private static final class RecordingScheduler implements DelayedTaskScheduler {

        private List<Id> due = List.of();
        private int lastLimit;

        @Override
        public void schedule(Id taskId, Duration delay) {
        }

        @Override
        public List<Id> pollDue(int limit) {
            lastLimit = limit;
            return due;
        }

        @Override
        public void clear(Id taskId) {
        }
    }

    private static final class RecordingQueue implements TaskQueue {

        private final List<Id> enqueued = new ArrayList<>();

        @Override
        public void enqueue(Id taskId) {
            enqueued.add(taskId);
        }

        @Override
        public Optional<TaskMessage> poll() {
            return Optional.empty();
        }

        @Override
        public void acknowledge(TaskMessage message) {
        }
    }
}
