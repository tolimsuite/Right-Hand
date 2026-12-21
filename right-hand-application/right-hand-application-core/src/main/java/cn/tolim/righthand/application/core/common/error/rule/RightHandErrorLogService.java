package cn.tolim.righthand.application.core.common.error.rule;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.platform.mapper.RightHandErrorLogMapper;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.apache.commons.lang3.StringUtils;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class RightHandErrorLogService {

    private static final int RAW_MESSAGE_MAX_CHARS = 2048;

    private static final String GLOBAL_PROVIDER_PLACEHOLDER = "_global";

    private final RightHandErrorLogMapper errorLogMapper;

    public void recordHit(
            String providerCode,
            String modelCode,
            String taskId,
            int httpStatus,
            String rawMessage,
            Long ruleId,
            String matchedErrorCode) {
        record(providerCode, modelCode, taskId, httpStatus, rawMessage, ruleId, matchedErrorCode);
    }

    public void recordMiss(
            String providerCode,
            String modelCode,
            String taskId,
            int httpStatus,
            String rawMessage,
            String fallbackErrorCode) {
        record(providerCode, modelCode, taskId, httpStatus, rawMessage, null, fallbackErrorCode);
    }

    private void record(
            String providerCode,
            String modelCode,
            String taskId,
            int httpStatus,
            String rawMessage,
            Long ruleId,
            String matchedErrorCode) {
        if (StringUtils.isBlank(rawMessage)) {
            return;
        }
        try {
            String truncated = rawMessage.length() > RAW_MESSAGE_MAX_CHARS
                    ? rawMessage.substring(0, RAW_MESSAGE_MAX_CHARS)
                    : rawMessage;
            String hash = SecureUtil.md5(normalizeForHash(truncated));
            errorLogMapper.upsertSample(
                    StringUtils.defaultIfBlank(providerCode, GLOBAL_PROVIDER_PLACEHOLDER),
                    modelCode,
                    httpStatus <= 0 ? null : httpStatus,
                    truncated,
                    ruleId,
                    matchedErrorCode,
                    hash,
                    taskId);
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.application_core.common.error.rule.right_hand_error_log_service.1", e.getMessage()));
        }
    }

    private String normalizeForHash(String raw) {
        String s = raw.toLowerCase();
        s = s.replaceAll("[a-f0-9]{8,}", "*");
        s = s.replaceAll("\\d{4}-\\d{2}-\\d{2}[t\\s]\\d{2}:\\d{2}:\\d{2}[\\d:.+\\-z]*", "*");
        s = s.replaceAll("\\s+", " ").trim();
        return s;
    }
}
