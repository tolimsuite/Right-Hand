package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;

import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import java.util.Map;
import cn.tolim.righthand.sse.event.SseEvent;
import cn.tolim.righthand.sse.event.SseEventType;
import cn.tolim.righthand.sse.event.TaskDeltaData;
import cn.tolim.righthand.sse.event.TaskErrorData;
import cn.tolim.righthand.sse.event.TaskProgressData;
import cn.tolim.righthand.sse.event.TaskResultData;
import cn.tolim.righthand.sse.event.TaskSnapshotData;
import cn.tolim.righthand.sse.event.TaskStatusData;

public final class SseEventJson {

    private static final Map<SseEventType, Class<?>> DATA_TYPES = Map.of(
            SseEventType.TASK_SNAPSHOT, TaskSnapshotData.class,
            SseEventType.TASK_STATUS, TaskStatusData.class,
            SseEventType.TASK_PROGRESS, TaskProgressData.class,
            SseEventType.TASK_DELTA, TaskDeltaData.class,
            SseEventType.TASK_RESULT, TaskResultData.class,
            SseEventType.TASK_ERROR, TaskErrorData.class);

    private final ObjectMapper mapper;

    public SseEventJson(ObjectMapper mapper) {
        this.mapper = Validate.notNull(mapper, "mapper").copy().registerModule(instantModule());
        this.mapper.registerModule(eventModule(this.mapper));
    }

    public String toJson(SseEvent event) {
        try {
            return mapper.writeValueAsString(Validate.notNull(event, "event"));
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    public SseEvent fromJson(String json) {
        try {
            return mapper.readValue(Validate.notBlank(json, "json"), SseEvent.class);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static SimpleModule instantModule() {
        SimpleModule module = new SimpleModule("sse-instant");
        module.addSerializer(Instant.class, new InstantSerializer());
        module.addDeserializer(Instant.class, new InstantDeserializer());
        return module;
    }

    private static SimpleModule eventModule(ObjectMapper mapper) {
        SimpleModule module = new SimpleModule("sse-event");
        module.addDeserializer(SseEvent.class, new SseEventReader(mapper));
        return module;
    }

    // Replay must return the same payload record that fan-out produced, keyed by the event type.
    private static final class SseEventReader extends JsonDeserializer<SseEvent> {

        private final ObjectMapper mapper;

        private SseEventReader(ObjectMapper mapper) {
            this.mapper = mapper;
        }

        @Override
        public SseEvent deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            JsonNode node = parser.getCodec().readTree(parser);
            SseEventType type = SseEventType.fromCode(node.path("type").asText());
            return new SseEvent(
                    node.path("seq").asLong(),
                    Id.of(node.path("taskId").asText()),
                    type,
                    mapper.treeToValue(node.path("data"), DATA_TYPES.get(type)),
                    mapper.treeToValue(node.path("at"), Instant.class));
        }
    }

    private static final class InstantSerializer extends JsonSerializer<Instant> {

        @Override
        public void serialize(Instant value, JsonGenerator generator, SerializerProvider serializers)
                throws IOException {
            generator.writeString(DateTimeFormatter.ISO_INSTANT.format(value));
        }
    }

    private static final class InstantDeserializer extends JsonDeserializer<Instant> {

        @Override
        public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
            if (parser.hasToken(JsonToken.VALUE_STRING)) {
                String text = parser.getText();
                try {
                    return Instant.parse(text);
                } catch (DateTimeParseException exception) {
                    throw context.weirdStringException(text, Instant.class, "Expected an ISO-8601 instant");
                }
            }
            return (Instant) context.handleUnexpectedToken(Instant.class, parser);
        }
    }
}
