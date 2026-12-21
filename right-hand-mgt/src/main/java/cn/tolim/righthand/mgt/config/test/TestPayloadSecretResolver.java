package cn.tolim.righthand.mgt.config.test;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.mgt.config.ConfigSecretMask;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import java.util.Locale;
import java.util.Map;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Component;

@Slf4j
@Component
@RequiredArgsConstructor
public class TestPayloadSecretResolver {

    private final IRightHandConfigService rightHandConfigService;

    private static final Map<String, String> TESTKEY_TO_CATEGORY = Map.of(
            "smtp", "mail",
            "sms", "sms",
            "image-moderation", "image_moderation");

    private static final List<String> SECRET_KEYWORDS = List.of(
            "secret",
            "password",
            "passwd",
            "pwd",
            "accesskey",
            "apikey",
            "api_key",
            "privatekey",
            "private_key",
            "token",
            "appsecret",
            "signkey",
            "mchkey");

    public void restoreMaskedSecrets(String testKey, Map<String, Object> payload) {
        if (StrUtil.isBlank(testKey) || payload == null) {
            return;
        }
        if ("oss".equals(testKey)) {
            resolveStorageCredentials(payload);
            return;
        }
        String category = TESTKEY_TO_CATEGORY.get(testKey);
        if (category == null) {
            return;
        }
        for (Map.Entry<String, Object> entry : payload.entrySet()) {
            if (!(entry.getValue() instanceof String submitted)) {
                continue;
            }
            String configName = entry.getKey();
            if (!isSecret(configName)) {
                continue;
            }
            String stored;
            try {
                stored = rightHandConfigService.getConfigValue(category, configName);
            } catch (Exception e) {
                log.warn(Messages.get(
                        "log.mgt.config.test.test_payload_secret_resolver.1",
                        category,
                        e.getClass().getSimpleName()));
                continue;
            }
            if (StrUtil.isBlank(stored)) {
                continue;
            }
            if (StrUtil.isBlank(submitted) || ConfigSecretMask.matches(submitted, stored)) {
                entry.setValue(stored);
            }
        }
    }

    private void resolveStorageCredentials(Map<String, Object> payload) {
        Object mode = payload.get("uploadMode");
        String provider = mode instanceof String value ? StrUtil.blankToDefault(value.trim(), "oss") : "oss";
        switch (provider.toLowerCase(Locale.ROOT)) {
            case "oss" -> {
                resolveStorageSecret(payload, "accessKeyId");
                resolveStorageSecret(payload, "accessKeySecret");
            }
            case "cos" -> {
                resolveStorageSecret(payload, "cosSecretId");
                resolveStorageSecret(payload, "cosSecretKey");
            }
            case "qiniu" -> {
                resolveStorageSecret(payload, "qiniuAccessKey");
                resolveStorageSecret(payload, "qiniuSecretKey");
            }
            default -> {}
        }
    }

    private void resolveStorageSecret(Map<String, Object> payload, String field) {
        Object value = payload.get(field);
        if (value != null && !(value instanceof String)) {
            payload.remove(field);
            return;
        }
        String submitted = StrUtil.trim((String) value);
        if (StrUtil.isNotBlank(submitted) && !ConfigSecretMask.isPlaceholder(submitted)) {
            return;
        }

        payload.remove(field);
        try {
            String stored = rightHandConfigService.getConfigValue("oss", field);
            if (StrUtil.isNotBlank(stored)
                    && !ConfigSecretMask.isPlaceholder(stored)
                    && (StrUtil.isBlank(submitted) || ConfigSecretMask.matches(submitted, stored))) {
                payload.put(field, stored);
            }
        } catch (Exception e) {
            log.warn(Messages.get(
                    "log.mgt.config.test.test_payload_secret_resolver.2",
                    field,
                    e.getClass().getSimpleName()));
        }
    }

    private boolean isSecret(String configName) {
        if (StrUtil.isBlank(configName)) {
            return false;
        }
        String lower = configName.trim().toLowerCase();
        for (String kw : SECRET_KEYWORDS) {
            if (lower.contains(kw)) {
                return true;
            }
        }
        return false;
    }
}
