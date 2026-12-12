package cn.tolim.righthand.infra.config;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.binder.MeterBinder;
import io.micrometer.core.instrument.simple.SimpleMeterRegistry;
import org.junit.jupiter.api.Test;

import static org.assertj.core.api.Assertions.assertThat;

class ObservabilityConfigurationTest {

    private static final String TASK_OUTCOME_COUNTER = "right_hand_task_outcome_total";

    @Test
    void registersZeroCountOutcomeCounterForEveryTaskStatus() {
        SimpleMeterRegistry registry = new SimpleMeterRegistry();

        taskOutcomeMetrics().bindTo(registry);

        assertThat(registry.find(TASK_OUTCOME_COUNTER).counters())
                .hasSize(TaskStatus.values().length);
        for (TaskStatus status : TaskStatus.values()) {
            Counter counter = registry.find(TASK_OUTCOME_COUNTER).tag("state", status.code()).counter();
            assertThat(counter).as("counter for state %s", status.code()).isNotNull();
            assertThat(counter.count()).as("count for state %s", status.code()).isZero();
        }
    }

    private static MeterBinder taskOutcomeMetrics() {
        return new ObservabilityConfiguration().taskOutcomeMetrics();
    }
}
