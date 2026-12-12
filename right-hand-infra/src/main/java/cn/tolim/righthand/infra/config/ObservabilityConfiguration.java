package cn.tolim.righthand.infra.config;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.metrics.MetricNames;
import io.micrometer.core.instrument.Counter;
import io.micrometer.core.instrument.binder.MeterBinder;
import org.springframework.context.annotation.Bean;
import org.springframework.context.annotation.Configuration;

@Configuration(proxyBeanMethods = false)
public class ObservabilityConfiguration {

    @Bean
    public MeterBinder taskOutcomeMetrics() {
        String name = MetricNames.counter("task", "outcome");
        return registry -> {
            for (TaskStatus status : TaskStatus.values()) {
                Counter.builder(name)
                        .description("Task state transitions by resulting state")
                        .tag("state", status.code())
                        .register(registry);
            }
        };
    }
}
