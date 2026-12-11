package cn.tolim.righthand.infra.queue;

import org.springframework.data.domain.Range;
import org.springframework.data.redis.RedisSystemException;
import org.springframework.data.redis.connection.stream.Consumer;
import org.springframework.data.redis.connection.stream.MapRecord;
import org.springframework.data.redis.connection.stream.PendingMessage;
import org.springframework.data.redis.connection.stream.PendingMessages;
import org.springframework.data.redis.connection.stream.ReadOffset;
import org.springframework.data.redis.connection.stream.RecordId;
import org.springframework.data.redis.connection.stream.StreamOffset;
import org.springframework.data.redis.connection.stream.StreamReadOptions;
import org.springframework.data.redis.core.StringRedisTemplate;

import java.time.Duration;
import java.util.ArrayList;
import java.util.List;
import java.util.Map;
import java.util.Optional;

public final class SpringStreamGateway implements StreamGateway {

    private final StringRedisTemplate template;

    public SpringStreamGateway(StringRedisTemplate template) {
        this.template = template;
    }

    @Override
    public void ensureGroup(String stream, String group) {
        try {
            template.<String, String>opsForStream().createGroup(stream, ReadOffset.from("0"), group);
        } catch (RedisSystemException exception) {
            if (!isBusyGroup(exception)) {
                throw exception;
            }
        }
    }

    @Override
    public String append(String stream, Map<String, String> fields) {
        RecordId recordId = template.<String, String>opsForStream().add(stream, fields);
        return recordId.getValue();
    }

    @Override
    public Optional<StreamMessage> readOne(String stream, String group, String consumer, Duration block) {
        List<MapRecord<String, String, String>> records = template.<String, String>opsForStream().read(
                Consumer.from(group, consumer),
                StreamReadOptions.empty().count(1).block(block),
                StreamOffset.create(stream, ReadOffset.lastConsumed()));
        if (records == null || records.isEmpty()) {
            return Optional.empty();
        }
        MapRecord<String, String, String> record = records.getFirst();
        return Optional.of(new StreamMessage(record.getId().getValue(), record.getValue()));
    }

    @Override
    public List<StreamMessage> reclaim(String stream, String group, String consumer, Duration minIdle, int count) {
        PendingMessages pending = template.<String, String>opsForStream()
                .pending(stream, group, Range.unbounded(), count, minIdle);
        if (pending == null || pending.isEmpty()) {
            return List.of();
        }
        List<RecordId> recordIds = new ArrayList<>();
        for (PendingMessage message : pending) {
            recordIds.add(message.getId());
        }
        List<MapRecord<String, String, String>> claimed = template.<String, String>opsForStream()
                .claim(stream, group, consumer, minIdle, recordIds.toArray(RecordId[]::new));
        return claimed.stream()
                .map(record -> new StreamMessage(record.getId().getValue(), record.getValue()))
                .toList();
    }

    @Override
    public void acknowledge(String stream, String group, String receiptHandle) {
        template.<String, String>opsForStream().acknowledge(stream, group, RecordId.of(receiptHandle));
    }

    private static boolean isBusyGroup(RedisSystemException exception) {
        Throwable cause = exception.getMostSpecificCause();
        String message = cause == null ? exception.getMessage() : cause.getMessage();
        return message != null && message.contains("BUSYGROUP");
    }
}
