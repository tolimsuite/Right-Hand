package cn.tolim.righthand.infra.queue;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneOffset;
import java.util.LinkedHashSet;
import java.util.List;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class RedisDelayedTaskSchedulerTest {

    private static final String KEY = "right-hand:tasks:delayed";
    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final double NOW_MILLIS = NOW.toEpochMilli();

    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    private final ZSetOperations<String, String> zset = zsetOperations();
    private final RedisDelayedTaskScheduler scheduler =
            new RedisDelayedTaskScheduler(template, Clock.fixed(NOW, ZoneOffset.UTC));

    @BeforeEach
    void stubZSetOperations() {
        doReturn(zset).when(template).opsForZSet();
    }

    @Test
    void scheduleAddsTheMemberScoredByItsReadyTime() {
        Id taskId = Id.generate();

        scheduler.schedule(taskId, Duration.ofSeconds(30));

        verify(zset).add(KEY, taskId.value(), NOW_MILLIS + 30_000);
    }

    @Test
    void pollDueReturnsOnlyTheMembersItRemoved() {
        Id first = Id.generate();
        Id second = Id.generate();
        when(zset.rangeByScore(KEY, 0, NOW_MILLIS, 0, 10))
                .thenReturn(new LinkedHashSet<>(List.of(first.value(), second.value())));
        when(zset.remove(KEY, first.value())).thenReturn(1L);
        when(zset.remove(KEY, second.value())).thenReturn(0L);

        assertEquals(List.of(first), scheduler.pollDue(10));
    }

    @Test
    void pollDueReturnsNothingWhenNoTaskIsDue() {
        when(zset.rangeByScore(KEY, 0, NOW_MILLIS, 0, 10)).thenReturn(new LinkedHashSet<>());
        assertTrue(scheduler.pollDue(10).isEmpty());
    }

    @Test
    void pollDueReturnsNothingWhenTheStoreIsUnavailable() {
        when(zset.rangeByScore(KEY, 0, NOW_MILLIS, 0, 10)).thenReturn(null);
        assertTrue(scheduler.pollDue(10).isEmpty());
    }

    @Test
    void clearRemovesTheScheduledMember() {
        Id taskId = Id.generate();

        scheduler.clear(taskId);

        verify(zset).remove(KEY, taskId.value());
    }

    @Test
    void rejectsInvalidArguments() {
        Id taskId = Id.generate();
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> scheduler.schedule(null, Duration.ofSeconds(1))).errorCode());
        assertThrows(BizException.class, () -> scheduler.schedule(taskId, null));
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> scheduler.schedule(taskId, Duration.ofSeconds(-1)))
                        .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> scheduler.pollDue(0)).errorCode());
        assertThrows(BizException.class, () -> scheduler.clear(null));
    }

    @Test
    void rejectsInvalidConstruction() {
        Clock clock = Clock.fixed(NOW, ZoneOffset.UTC);
        assertThrows(BizException.class, () -> new RedisDelayedTaskScheduler(null, clock));
        assertThrows(BizException.class, () -> new RedisDelayedTaskScheduler(template, null));
    }

    @SuppressWarnings("unchecked")
    private static ZSetOperations<String, String> zsetOperations() {
        return mock(ZSetOperations.class);
    }
}
