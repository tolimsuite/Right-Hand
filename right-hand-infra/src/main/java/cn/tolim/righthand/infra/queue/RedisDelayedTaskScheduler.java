package cn.tolim.righthand.infra.queue;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.DelayedTaskScheduler;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Set;

public final class RedisDelayedTaskScheduler implements DelayedTaskScheduler {

    static final String DELAYED_TASKS_KEY = "right-hand:tasks:delayed";

    private final StringRedisTemplate template;
    private final Clock clock;

    public RedisDelayedTaskScheduler(StringRedisTemplate template) {
        this(template, Clock.systemUTC());
    }

    RedisDelayedTaskScheduler(StringRedisTemplate template, Clock clock) {
        this.template = Validate.notNull(template, "template");
        this.clock = Validate.notNull(clock, "clock");
    }

    @Override
    public void schedule(Id taskId, Duration delay) {
        Validate.notNull(taskId, "taskId");
        Validate.notNull(delay, "delay");
        Validate.isTrue(!delay.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "delay");
        long readyAt = Instant.now(clock).plus(delay).toEpochMilli();
        template.opsForZSet().add(DELAYED_TASKS_KEY, taskId.value(), readyAt);
    }

    @Override
    public List<Id> pollDue(int limit) {
        Validate.range(limit, "limit", 1, Integer.MAX_VALUE);
        Set<String> candidates = template.opsForZSet()
                .rangeByScore(DELAYED_TASKS_KEY, 0, Instant.now(clock).toEpochMilli(), 0, limit);
        if (candidates == null) {
            return List.of();
        }
        List<Id> due = new ArrayList<>();
        for (String candidate : candidates) {
            // Only the caller that removes the member promotes it, so concurrent pollers cannot duplicate a retry.
            Long removed = template.opsForZSet().remove(DELAYED_TASKS_KEY, candidate);
            if (removed != null && removed > 0) {
                due.add(Id.of(candidate));
            }
        }
        return due;
    }

    @Override
    public void clear(Id taskId) {
        Validate.notNull(taskId, "taskId");
        template.opsForZSet().remove(DELAYED_TASKS_KEY, taskId.value());
    }
}
