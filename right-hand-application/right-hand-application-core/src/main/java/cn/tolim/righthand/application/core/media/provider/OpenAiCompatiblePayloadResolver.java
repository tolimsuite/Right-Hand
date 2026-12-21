package cn.tolim.righthand.application.core.media.provider;

import cn.tolim.righthand.communal.utils.ProviderEndpointUtils;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import java.util.HashMap;
import java.util.LinkedHashMap;
import java.util.Map;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;

@Slf4j
public final class OpenAiCompatiblePayloadResolver {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> MAP_TYPE = new TypeReference<>() {};
    private static final TypeReference<Map<String, String>> STRING_MAP_TYPE = new TypeReference<>() {};

    private OpenAiCompatiblePayloadResolver() {}

    public static Map<String, Object> mergeExtraBody(
            String providerExtraBodyJson, String modelExtraBodyJson, Map<String, Object> requestOptions) {
        Map<String, Object> merged = new LinkedHashMap<>();
        Map<String, Object> providerLevel = parseObject(providerExtraBodyJson, "provider extra_body");
        if (providerLevel != null) {
            merged.putAll(providerLevel);
        }
        Map<String, Object> modelLevel = parseObject(modelExtraBodyJson, "model extra_body");
        if (modelLevel != null) {
            merged.putAll(modelLevel);
        }
        if (requestOptions != null && !requestOptions.isEmpty()) {
            merged.putAll(requestOptions);
        }
        return merged.isEmpty() ? null : merged;
    }

    public static Map<String, String> parseExtraHeaders(String extraHeadersJson) {
        if (StringUtils.isBlank(extraHeadersJson)) {
            return null;
        }
        try {
            Map<String, String> result = MAPPER.readValue(extraHeadersJson, STRING_MAP_TYPE);
            return (result == null || result.isEmpty()) ? null : result;
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.open_ai_compatible_payload_resolver.1", e.getMessage()));
            return null;
        }
    }

    public static String buildApiUrl(String baseUrl, String apiSuffix, String extraQueryJson) {
        if (StringUtils.isBlank(baseUrl) || StringUtils.isBlank(apiSuffix)) {
            return null;
        }
        String url = ProviderEndpointUtils.buildSubmitUrl(baseUrl, apiSuffix);
        if (StringUtils.isBlank(extraQueryJson)) {
            return url;
        }
        Map<String, Object> params = parseObject(extraQueryJson, "provider extra_query");
        if (params == null || params.isEmpty()) {
            return url;
        }
        StringBuilder sb = new StringBuilder(url);
        sb.append(url.contains("?") ? '&' : '?');
        boolean first = true;
        for (Map.Entry<String, Object> e : params.entrySet()) {
            if (e.getValue() == null) {
                continue;
            }
            if (!first) {
                sb.append('&');
            }
            sb.append(java.net.URLEncoder.encode(e.getKey(), java.nio.charset.StandardCharsets.UTF_8))
                    .append('=')
                    .append(java.net.URLEncoder.encode(
                            String.valueOf(e.getValue()), java.nio.charset.StandardCharsets.UTF_8));
            first = false;
        }
        return sb.toString();
    }

    private static Map<String, Object> parseObject(String json, String label) {
        if (StringUtils.isBlank(json)) {
            return null;
        }
        try {
            Map<String, Object> map = MAPPER.readValue(json, MAP_TYPE);
            return (map == null || map.isEmpty()) ? null : new HashMap<>(map);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.open_ai_compatible_payload_resolver.2",
                    label,
                    e.getMessage()));
            return null;
        }
    }
}
