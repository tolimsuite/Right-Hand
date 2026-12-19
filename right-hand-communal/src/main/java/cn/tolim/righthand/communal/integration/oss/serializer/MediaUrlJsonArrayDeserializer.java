package cn.tolim.righthand.communal.integration.oss.serializer;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.io.IOException;
import java.util.ArrayList;
import java.util.List;
import java.util.Objects;

public class MediaUrlJsonArrayDeserializer extends JsonDeserializer<String> {
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private volatile OssConfigManager cachedManager;

    @Override
    public String deserialize(JsonParser p, DeserializationContext ctxt) throws IOException {
        String value = p.getValueAsString();
        if (StrUtil.isBlank(value)) {
            return value;
        }
        OssConfigManager manager = resolveManager();
        if (Objects.isNull(manager)) {
            return value;
        }
        OssProperties properties = manager.getOssProperties();
        if (Objects.isNull(properties)) {
            return value;
        }
        try {
            JsonNode node = MAPPER.readTree(value);
            if (!node.isArray()) {
                return stripDomain(value, properties);
            }
            List<String> stripped = new ArrayList<>();
            for (JsonNode item : node) {
                stripped.add(stripDomain(item.asText(""), properties));
            }
            return MAPPER.writeValueAsString(stripped);
        } catch (Exception ex) {
            return value;
        }
    }

    private String stripDomain(String url, OssProperties properties) {
        if (StrUtil.isBlank(url)) {
            return url;
        }
        String cdn = trim(properties.getCdnDomain());
        if (StrUtil.isNotBlank(cdn) && url.startsWith(cdn)) {
            String rest = url.substring(cdn.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        String local = trim(properties.getLocalDomain());
        if (StrUtil.isNotBlank(local) && url.startsWith(local)) {
            String rest = url.substring(local.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        return url;
    }

    private String trim(String d) {
        if (StrUtil.isBlank(d)) {
            return d;
        }
        return d.endsWith("/") ? d.substring(0, d.length() - 1) : d;
    }

    private OssConfigManager resolveManager() {
        if (Objects.nonNull(cachedManager)) {
            return cachedManager;
        }
        try {
            cachedManager = SpringUtils.getBean(OssConfigManager.class);
        } catch (Exception ignore) {
        }
        return cachedManager;
    }
}
