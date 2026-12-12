package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.core.ZSetOperations;

import java.time.Duration;
import java.time.Instant;
import java.util.Comparator;
import java.util.List;
import java.util.Set;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;

public final class RedisSseEventStore implements SseEventStore {

    private static final String SEQUENCE_KEY_PREFIX = "right-hand:sse:seq:";
    private static final String EVENTS_KEY_PREFIX = "right-hand:sse:events:";
    private static final Duration EVENTS_TTL = Duration.ofHours(1);

    private final StringRedisTemplate template;
    private final SseEventJson json;

    public RedisSseEventStore(StringRedisTemplate template, ObjectMapper mapper) {
        this.template = Validate.notNull(template, "template");
        this.json = new SseEventJson(mapper);
    }

    @Override
    public SseEvent append(Id taskId, SseEventType type, Object data) {
        Validate.notNull(taskId, "taskId");
        String sequenceKey = SEQUENCE_KEY_PREFIX + taskId.value();
        String eventsKey = EVENTS_KEY_PREFIX + taskId.value();
        Long seq = template.opsForValue().increment(sequenceKey);
        Validate.isTrue(seq != null, CommunalErrorCode.INTERNAL_ERROR, "sse sequence");
        SseEvent event = new SseEvent(seq, taskId, type, data, Instant.now());
        template.opsForZSet().add(eventsKey, json.toJson(event), seq);
        template.opsForZSet().removeRange(eventsKey, 0, -(RETAINED_EVENTS_PER_TASK + 1));
        template.expire(sequenceKey, EVENTS_TTL);
        template.expire(eventsKey, EVENTS_TTL);
        return event;
    }

    @Override
    public List<SseEvent> after(Id taskId, long lastSeq) {
        Validate.notNull(taskId, "taskId");
        Validate.range(lastSeq, "lastSeq", 0, Long.MAX_VALUE);
        String eventsKey = EVENTS_KEY_PREFIX + taskId.value();
        Set<String> members = template.opsForZSet()
                .rangeByScore(eventsKey, lastSeq + 1.0, Double.POSITIVE_INFINITY);
        if (members == null) {
            return List.of();
        }
        return members.stream()
                .map(json::fromJson)
                .sorted(Comparator.comparingLong(SseEvent::seq))
                .toList();
    }

    @Override
    public long earliestSeq(Id taskId) {
        Validate.notNull(taskId, "taskId");
        Set<ZSetOperations.TypedTuple<String>> first = template.opsForZSet()
                .rangeWithScores(EVENTS_KEY_PREFIX + taskId.value(), 0, 0);
        if (first == null || first.isEmpty()) {
            return 0L;
        }
        Double score = first.iterator().next().getScore();
        Validate.isTrue(score != null, CommunalErrorCode.INTERNAL_ERROR, "sse earliest sequence");
        return score.longValue();
    }
}
