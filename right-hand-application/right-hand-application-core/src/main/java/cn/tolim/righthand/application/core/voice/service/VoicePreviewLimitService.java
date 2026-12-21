package cn.tolim.righthand.application.core.voice.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.i18n.Messages;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Slf4j
@Service
@RequiredArgsConstructor
public class VoicePreviewLimitService {
    private static final String CONFIG_CATEGORY_VOICE = "voice";

    private static final String CONFIG_KEY_PREVIEW_MAX_SECONDS = "voice_preview_max_seconds";

    private static final double CHARS_PER_SECOND = 4.5D;

    private static final int DEFAULT_MAX_CHARS = 15;

    private final IRightHandConfigService rightHandConfigService;

    public Limit getLimit() {
        try {
            String value = rightHandConfigService.getConfigValue(CONFIG_CATEGORY_VOICE, CONFIG_KEY_PREVIEW_MAX_SECONDS);
            if (StrUtil.isBlank(value)) {
                return fallback();
            }
            int maxSeconds = Integer.parseInt(value.trim());
            if (maxSeconds <= 0) {
                log.info(Messages.get("log.application_core.voice.service.voice_preview_limit_service.1", value));
                return fallback();
            }
            int estimatedMaxChars = Math.max(1, (int) Math.floor(maxSeconds * CHARS_PER_SECOND));
            return new Limit(maxSeconds, estimatedMaxChars);
        } catch (Exception e) {
            log.error(
                    Messages.get("log.application_core.voice.service.voice_preview_limit_service.2", DEFAULT_MAX_CHARS),
                    e);
            return fallback();
        }
    }

    private Limit fallback() {
        return new Limit(null, DEFAULT_MAX_CHARS);
    }

    public record Limit(Integer maxSeconds, int estimatedMaxChars) {}
}
