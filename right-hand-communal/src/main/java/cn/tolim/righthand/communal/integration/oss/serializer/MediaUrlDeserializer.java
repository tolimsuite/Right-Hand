package cn.tolim.righthand.communal.integration.oss.serializer;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.communal.integration.oss.config.OssConfigManager;
import cn.tolim.righthand.communal.integration.oss.properties.OssProperties;
import cn.tolim.righthand.communal.utils.spring.SpringUtils;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import java.io.IOException;
import java.util.Objects;

public class MediaUrlDeserializer extends JsonDeserializer<String> {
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
        String cdnDomain = stripTrailingSlash(properties.getCdnDomain());
        if (StrUtil.isNotBlank(cdnDomain) && value.startsWith(cdnDomain)) {
            String rest = value.substring(cdnDomain.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        String localDomain = stripTrailingSlash(properties.getLocalDomain());
        if (StrUtil.isNotBlank(localDomain) && value.startsWith(localDomain)) {
            String rest = value.substring(localDomain.length());
            return rest.startsWith("/") ? rest : "/" + rest;
        }
        return value;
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

    private String stripTrailingSlash(String domain) {
        if (StrUtil.isBlank(domain)) {
            return domain;
        }
        return domain.endsWith("/") ? domain.substring(0, domain.length() - 1) : domain;
    }
}
