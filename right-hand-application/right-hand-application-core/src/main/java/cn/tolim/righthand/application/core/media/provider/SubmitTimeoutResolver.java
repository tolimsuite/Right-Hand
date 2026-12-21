package cn.tolim.righthand.application.core.media.provider;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.domain.vo.AiModelConfigVo;
import cn.tolim.righthand.support.i18n.Messages;
import com.fasterxml.jackson.databind.JsonNode;
import com.fasterxml.jackson.databind.ObjectMapper;
import lombok.extern.slf4j.Slf4j;

@Slf4j
public final class SubmitTimeoutResolver {

    private SubmitTimeoutResolver() {}

    private static final ObjectMapper MAPPER = new ObjectMapper();

    private static final String KEY_SUBMIT_TIMEOUT_SECONDS = "submitTimeoutSeconds";

    private static final int MIN_SECONDS = 1;

    private static final int MAX_SECONDS = 3600;

    public static int resolveMs(AiModelConfigVo modelConfig, int fallbackMs) {
        Integer seconds = readSeconds(modelConfig == null ? null : modelConfig.getCapabilityJson());
        if (seconds == null) {
            return fallbackMs;
        }
        if (seconds < MIN_SECONDS || seconds > MAX_SECONDS) {
            log.warn(Messages.get(
                    "log.application_core.media.provider.submit_timeout_resolver.1",
                    seconds,
                    MIN_SECONDS,
                    MAX_SECONDS,
                    fallbackMs));
            return fallbackMs;
        }
        return seconds * 1000;
    }

    private static Integer readSeconds(String capabilityJson) {
        if (StrUtil.isBlank(capabilityJson)) {
            return null;
        }
        try {
            JsonNode node = MAPPER.readTree(capabilityJson).get(KEY_SUBMIT_TIMEOUT_SECONDS);
            if (node != null && node.isNumber()) {
                return (int) Math.floor(node.doubleValue());
            }
        } catch (Exception e) {
            log.warn(Messages.get("log.application_core.media.provider.submit_timeout_resolver.2", e.getMessage()));
        }
        return null;
    }
}
