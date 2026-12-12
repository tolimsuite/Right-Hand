package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.store.SseEventJson;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.node.ObjectNode;
import org.slf4j.Logger;
import org.slf4j.LoggerFactory;
import org.springframework.context.SmartLifecycle;
import org.springframework.dao.DataAccessException;
import org.springframework.data.redis.connection.Message;
import org.springframework.data.redis.core.StringRedisTemplate;
import org.springframework.data.redis.listener.ChannelTopic;
import org.springframework.data.redis.listener.RedisMessageListenerContainer;

import java.nio.charset.StandardCharsets;
import java.util.UUID;
import java.util.function.Consumer;

public final class RedisSseEventRelay implements SseEventRelay, SmartLifecycle {

    private static final Logger log = LoggerFactory.getLogger(RedisSseEventRelay.class);
    private static final String ORIGIN_FIELD = "origin";
    private static final String EVENT_FIELD = "event";

    private final StringRedisTemplate template;
    private final ObjectMapper mapper;
    private final SseEventJson json;
    private final Consumer<SseEvent> fanout;
    private final String channel;
    private final String origin;
    private final RedisMessageListenerContainer container = new RedisMessageListenerContainer();
    private volatile boolean running;

    public RedisSseEventRelay(StringRedisTemplate template, ObjectMapper mapper, Consumer<SseEvent> fanout,
                              String channel) {
        this.template = Validate.notNull(template, "template");
        this.mapper = Validate.notNull(mapper, "mapper");
        this.json = new SseEventJson(mapper);
        this.fanout = Validate.notNull(fanout, "fanout");
        this.channel = Validate.notBlank(channel, "channel");
        this.origin = UUID.randomUUID().toString();
    }

    @Override
    public void publish(SseEvent event) {
        Validate.notNull(event, "event");
        try {
            template.convertAndSend(channel, encode(event));
        } catch (DataAccessException failure) {
            // Local fan-out already ran; a lost broadcast degrades to single-instance delivery.
            log.warn("sse broadcast publish failed taskId={} channel={}", event.taskId().value(), channel, failure);
        }
    }

    @Override
    public void start() {
        container.setConnectionFactory(Validate.notNull(template.getConnectionFactory(), "connectionFactory"));
        container.addMessageListener(this::receive, new ChannelTopic(channel));
        container.afterPropertiesSet();
        container.start();
        running = true;
    }

    @Override
    public void stop() {
        running = false;
        container.stop();
        try {
            container.destroy();
        } catch (Exception failure) {
            // The context is already shutting down; a failed teardown must not abort the remaining lifecycle.
            log.warn("sse broadcast relay shutdown failed channel={}", channel, failure);
        }
    }

    @Override
    public boolean isRunning() {
        return running;
    }

    // The publishing instance also receives its own message; the origin check keeps that from delivering twice.
    void receive(Message message, byte[] pattern) {
        Delivery delivery;
        try {
            delivery = decode(new String(message.getBody(), StandardCharsets.UTF_8));
        } catch (BizException malformed) {
            log.warn("sse broadcast dropped an unreadable payload channel={}", channel);
            return;
        }
        if (origin.equals(delivery.origin())) {
            return;
        }
        fanout.accept(delivery.event());
    }

    private String encode(SseEvent event) {
        try {
            ObjectNode envelope = mapper.createObjectNode();
            envelope.put(ORIGIN_FIELD, origin);
            envelope.set(EVENT_FIELD, mapper.readTree(json.toJson(event)));
            return mapper.writeValueAsString(envelope);
        } catch (JsonProcessingException failure) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, failure);
        }
    }

    private Delivery decode(String payload) {
        try {
            JsonNode envelope = mapper.readTree(payload);
            String receivedOrigin = envelope.path(ORIGIN_FIELD).asText();
            if (receivedOrigin.isBlank()) {
                throw new BizException(CommunalErrorCode.INTERNAL_ERROR, ORIGIN_FIELD);
            }
            return new Delivery(receivedOrigin,
                    json.fromJson(mapper.writeValueAsString(envelope.path(EVENT_FIELD))));
        } catch (JsonProcessingException failure) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, failure);
        }
    }

    private record Delivery(String origin, SseEvent event) {
    }
}
