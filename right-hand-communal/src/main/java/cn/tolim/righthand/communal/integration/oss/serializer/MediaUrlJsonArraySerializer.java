package cn.tolim.righthand.communal.integration.oss.serializer;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.oss.util.MediaUrlResolver;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MediaUrlJsonArraySerializer extends JsonSerializer<String> {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private volatile MediaUrlResolver cachedResolver;

    @Override
    public void serialize(String value, JsonGenerator gen, SerializerProvider serializers) throws IOException {
        if (StrUtil.isBlank(value)) {
            gen.writeString(value);
            return;
        }
        MediaUrlResolver resolver = resolveResolver();
        if (Objects.isNull(resolver)) {
            gen.writeString(value);
            return;
        }
        try {
            JsonNode node = MAPPER.readTree(value);
            if (!node.isArray()) {
                gen.writeString(resolver.toFullUrl(value));
                return;
            }
            List<String> resolved = new ArrayList<>();
            for (JsonNode item : node) {
                String url = item.asText("");
                resolved.add(resolver.toFullUrl(url));
            }
            gen.writeString(MAPPER.writeValueAsString(resolved));
        } catch (Exception ex) {
            gen.writeString(value);
        }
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
