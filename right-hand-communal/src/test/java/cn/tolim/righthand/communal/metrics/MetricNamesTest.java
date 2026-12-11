package cn.tolim.righthand.communal.metrics;

import cn.tolim.righthand.communal.error.BizException;
import org.junit.jupiter.api.Test;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class MetricNamesTest {

    @Test
    void buildsConsistentNames() {
        assertEquals("right_hand_task_created_total", MetricNames.counter("task", "created"));
        assertEquals("right_hand_task_queue_depth", MetricNames.gauge("task", "queue_depth"));
        assertEquals("right_hand_agent_run_seconds", MetricNames.histogram("agent", "run", "seconds"));
    }

    @Test
    void rejectsInvalidSegments() {
        assertThrows(BizException.class, () -> MetricNames.counter("Task", "created"));
        assertThrows(BizException.class, () -> MetricNames.histogram("agent", "run", "Seconds"));
    }
}
