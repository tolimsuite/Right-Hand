package cn.tolim.righthand.communal.integration.oss.serializer;

import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.SerializerProvider;
import java.io.IOException;
import java.util.Objects;

public class MediaUrlSerializer extends JsonSerializer<String> {
    private volatile MediaUrlResolver cachedResolver;

    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        if (Objects.isNull(value) || value.isEmpty()) {
            gen.writeString(value);
            return;
        }
        MediaUrlResolver resolver = resolveResolver();
        if (Objects.isNull(resolver)) {
            gen.writeString(value);
            return;
        }
        gen.writeString(resolver.toFullUrl(value));
    }

    private MediaUrlResolver resolveResolver() {
        if (Objects.nonNull(cachedResolver)) {
            return cachedResolver;
        }
        try {
            cachedResolver = SpringUtils.getBean(MediaUrlResolver.class);
        } catch (Exception ignore) {
        }
        return cachedResolver;
    }
}
