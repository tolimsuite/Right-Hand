package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasParticipant;
import cn.tolim.righthand.domain.canvas.CanvasParticipantUpdate;
import cn.tolim.righthand.domain.canvas.CanvasPresenceRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Instant;
import java.util.Comparator;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Set;

public final class RedisCanvasPresenceRepository implements CanvasPresenceRepository {

    private static final String KEY_PREFIX = "right-hand:canvas-presence:";
    private static final String MEMBERS_SUFFIX = ":members";
    private static final String EXPIRY_SUFFIX = ":expiry";

    private final StringRedisTemplate redis;
    private final ObjectMapper mapper;

    public RedisCanvasPresenceRepository(StringRedisTemplate redis, ObjectMapper mapper) {
        this.redis = Validate.notNull(redis, "redis");
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    @Override
    public void touch(Id canvasId, CanvasParticipant participant, Instant expiresAt) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(participant, "participant");
        Validate.notNull(expiresAt, "expiresAt");
        String membersKey = membersKey(canvasId);
        redis.opsForHash().put(membersKey, participant.participantId(), toJson(participant));
        redis.expireAt(membersKey, Date.from(expiresAt));
        String expiryKey = expiryKey(canvasId);
        redis.opsForZSet().add(expiryKey, participant.participantId(), expiresAt.toEpochMilli());
        redis.expireAt(expiryKey, Date.from(expiresAt));
    }

    @Override
    public List<CanvasParticipant> active(Id canvasId, Instant now) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(now, "now");
        String expiryKey = expiryKey(canvasId);
        redis.opsForZSet().removeRangeByScore(expiryKey, Double.NEGATIVE_INFINITY, now.toEpochMilli());
        Set<String> live = redis.opsForZSet().range(expiryKey, 0, -1);
        if (live.isEmpty()) {
            return List.of();
        }
        Map<Object, Object> members = redis.opsForHash().entries(membersKey(canvasId));
        return members.entrySet().stream()
                .filter(entry -> live.contains((String) entry.getKey()))
                .map(entry -> fromJson((String) entry.getValue()))
                .sorted(Comparator.comparing(CanvasParticipant::participantId))
                .toList();
    }

    @Override
    public boolean remove(Id canvasId, String participantId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notBlank(participantId, "participantId");
        Long removed = redis.opsForHash().delete(membersKey(canvasId), participantId);
        redis.opsForZSet().remove(expiryKey(canvasId), participantId);
        return removed > 0;
    }

    private String toJson(CanvasParticipant participant) {
        try {
            return mapper.writeValueAsString(
                    new StoredPresence(participant.update(), participant.lastSeenAt().toEpochMilli()));
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private CanvasParticipant fromJson(String json) {
        try {
            StoredPresence stored = mapper.readValue(json, StoredPresence.class);
            return new CanvasParticipant(stored.update(), Instant.ofEpochMilli(stored.lastSeenAtEpochMillis()));
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static String membersKey(Id canvasId) {
        return KEY_PREFIX + canvasId.value() + MEMBERS_SUFFIX;
    }

    private static String expiryKey(Id canvasId) {
        return KEY_PREFIX + canvasId.value() + EXPIRY_SUFFIX;
    }

    private record StoredPresence(CanvasParticipantUpdate update, long lastSeenAtEpochMillis) {
    }
}
