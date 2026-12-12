package cn.tolim.righthand.sse.store;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.JsonToken;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;

import java.io.IOException;
import java.time.Instant;
import java.time.format.DateTimeFormatter;
import java.time.format.DateTimeParseException;
import cn.tolim.righthand.sse.event.SseEvent;

final class SseEventJson {

    private final ObjectMapper mapper;

    SseEventJson(ObjectMapper mapper) {
        this.mapper = Validate.notNull(mapper, "mapper").copy().registerModule(instantModule());
    }

    String toJson(SseEvent event) {
        try {
            return mapper.writeValueAsString(Validate.notNull(event, "event"));
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    SseEvent fromJson(String json) {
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
