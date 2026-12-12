package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.mockito.InOrder;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ValueOperations;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.LinkedHashSet;
import java.util.List;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.anyDouble;
import static org.mockito.ArgumentMatchers.anyLong;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.inOrder;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskStatusData;

class RedisSseEventStoreTest {

    private static final Instant AT = Instant.parse("2026-01-02T03:04:05Z");

    private final StringRedisTemplate template = mock(StringRedisTemplate.class);
    private final ValueOperations<String, String> values = valueOperations();
    private final ZSetOperations<String, String> zset = zSetOperations();
    private final SseEventJson json = new SseEventJson(new ObjectMapper());
    private final RedisSseEventStore store = new RedisSseEventStore(template, new ObjectMapper());

    @BeforeEach
    void stubOperations() {
        when(template.opsForValue()).thenReturn(values);
        when(template.opsForZSet()).thenReturn(zset);
    }

    @Test
    void appendIncrementsTheSequenceAndStoresScoredJsonWithTtl() {
        Id taskId = Id.generate();
        when(values.increment("right-hand:sse:seq:" + taskId.value())).thenReturn(7L);

        SseEvent event = store.append(taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.RUNNING, AT));

        assertEquals(7L, event.seq());
        assertEquals(taskId, event.taskId());
        assertEquals(SseEventType.TASK_STATUS, event.type());

        ArgumentCaptor<String> member = ArgumentCaptor.forClass(String.class);
        verify(zset).add(eq("right-hand:sse:events:" + taskId.value()), member.capture(), eq(7.0));
        SseEvent stored = json.fromJson(member.getValue());
        assertEquals(event.seq(), stored.seq());
        assertEquals(event.taskId(), stored.taskId());
        assertEquals(event.type(), stored.type());
        assertEquals(event.at(), stored.at());
        assertEquals(TaskStatus.RUNNING, ((TaskStatusData) stored.data()).status());

        verify(zset).removeRange("right-hand:sse:events:" + taskId.value(), 0,
                -(SseEventStore.RETAINED_EVENTS_PER_TASK + 1));
        verify(template).expire("right-hand:sse:seq:" + taskId.value(), Duration.ofHours(1));
        verify(template).expire("right-hand:sse:events:" + taskId.value(), Duration.ofHours(1));
    }

    @Test
    void appendTrimsTheJournalAfterStoringTheNewEvent() {
        Id taskId = Id.generate();
        when(values.increment(anyString())).thenReturn(513L);

        store.append(taskId, SseEventType.TASK_PROGRESS, new TaskProgressData(taskId, 50, "half"));

        InOrder order = inOrder(zset);
        order.verify(zset).add(eq("right-hand:sse:events:" + taskId.value()), anyString(), eq(513.0));
        order.verify(zset).removeRange("right-hand:sse:events:" + taskId.value(), 0,
                -(SseEventStore.RETAINED_EVENTS_PER_TASK + 1));
    }

    @Test
    void appendFailsWhenTheSequenceCannotBeIncremented() {
        Id taskId = Id.generate();
        when(values.increment(anyString())).thenReturn(null);

        assertEquals(CommunalErrorCode.INTERNAL_ERROR, assertThrows(BizException.class,
                () -> store.append(taskId, SseEventType.TASK_STATUS,
                        new TaskStatusData(taskId, TaskStatus.RUNNING, AT))).errorCode());
        verify(zset, never()).add(anyString(), anyString(), anyDouble());
    }

    @Test
    void afterMapsMembersPastTheCursorInSequenceOrder() {
        Id taskId = Id.generate();
        SseEvent second = new SseEvent(2, taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 50, "half"), AT);
        SseEvent third = new SseEvent(3, taskId, SseEventType.TASK_PROGRESS,
                new TaskProgressData(taskId, 100, "done"), AT);
        when(zset.rangeByScore("right-hand:sse:events:" + taskId.value(), 2.0, Double.POSITIVE_INFINITY))
                .thenReturn(new LinkedHashSet<>(List.of(json.toJson(third), json.toJson(second))));

        List<SseEvent> replayed = store.after(taskId, 1);

        assertEquals(List.of(2L, 3L), replayed.stream().map(SseEvent::seq).toList());
        assertEquals(SseEventType.TASK_PROGRESS, replayed.get(0).type());
        assertEquals(50.0, ((TaskProgressData) replayed.get(0).data()).percent());
    }

    @Test
    void afterRestoresTheTerminalStatusPayloadForReplay() {
        Id taskId = Id.generate();
        SseEvent terminal = new SseEvent(4, taskId, SseEventType.TASK_STATUS,
                new TaskStatusData(taskId, TaskStatus.CANCELLED, AT), AT);
        when(zset.rangeByScore("right-hand:sse:events:" + taskId.value(), 1.0, Double.POSITIVE_INFINITY))
                .thenReturn(new LinkedHashSet<>(List.of(json.toJson(terminal))));

        List<SseEvent> replayed = store.after(taskId, 0);

        assertEquals(1, replayed.size());
        TaskStatusData data = (TaskStatusData) replayed.get(0).data();
        assertEquals(TaskStatus.CANCELLED, data.status());
    }

    @Test
    void afterReturnsAnEmptyListWithoutMatchingMembers() {
        when(zset.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(null);
        assertTrue(store.after(Id.generate(), 0).isEmpty());

        when(zset.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(Set.of());
        assertTrue(store.after(Id.generate(), 5).isEmpty());
    }

    @Test
    void afterRejectsCorruptedMembers() {
        when(zset.rangeByScore(anyString(), anyDouble(), anyDouble())).thenReturn(Set.of("{"));

        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> store.after(Id.generate(), 0)).errorCode());
    }

    @Test
    void afterRejectsANegativeCursor() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> store.after(Id.generate(), -1)).errorCode());
        verify(zset, never()).rangeByScore(anyString(), anyDouble(), anyDouble());
    }

    @Test
    void earliestSeqReadsTheFirstScoredMember() {
        Id taskId = Id.generate();
        ZSetOperations.TypedTuple<String> first = mock(ZSetOperations.TypedTuple.class);
        when(first.getScore()).thenReturn(6.0);
        when(zset.rangeWithScores("right-hand:sse:events:" + taskId.value(), 0, 0))
                .thenReturn(new LinkedHashSet<>(List.of(first)));

        assertEquals(6L, store.earliestSeq(taskId));
    }

    @Test
    void earliestSeqIsZeroWithoutRetainedMembers() {
        when(zset.rangeWithScores(anyString(), eq(0L), eq(0L))).thenReturn(null);
        assertEquals(0L, store.earliestSeq(Id.generate()));

        when(zset.rangeWithScores(anyString(), eq(0L), eq(0L))).thenReturn(Set.of());
        assertEquals(0L, store.earliestSeq(Id.generate()));
    }

    @Test
    void earliestSeqFailsWithoutAScore() {
        ZSetOperations.TypedTuple<String> first = mock(ZSetOperations.TypedTuple.class);
        when(first.getScore()).thenReturn(null);
        when(zset.rangeWithScores(anyString(), eq(0L), eq(0L)))
                .thenReturn(new LinkedHashSet<>(List.of(first)));

        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> store.earliestSeq(Id.generate())).errorCode());
    }

    @Test
    void earliestSeqRejectsAMissingTaskId() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> store.earliestSeq(null)).errorCode());
        verify(zset, never()).rangeWithScores(anyString(), anyLong(), anyLong());
    }

    @SuppressWarnings("unchecked")
    private static ValueOperations<String, String> valueOperations() {
        return mock(ValueOperations.class);
    }

    @SuppressWarnings("unchecked")
    private static ZSetOperations<String, String> zSetOperations() {
        return mock(ZSetOperations.class);
    }
}
