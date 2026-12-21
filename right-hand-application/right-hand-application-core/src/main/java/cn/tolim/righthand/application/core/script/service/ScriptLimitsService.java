package cn.tolim.righthand.application.core.script.service;

import cn.tolim.righthand.application.core.platform.service.IRightHandConfigService;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import lombok.extern.slf4j.Slf4j;
import org.springframework.stereotype.Service;

@Service
@Slf4j
@RequiredArgsConstructor
public class ScriptLimitsService {
    public static final int MOVIE_MAX_CHARS = 10_000;
    public static final int MAX_CONFIGURED_CHARS = 1_000_000;
    private static final String CATEGORY = "script";
    private static final Pattern LINE_BREAK = Pattern.compile("(?i)</?br\\s*/?>");
    private static final Pattern LETTER_OR_NUMBER = Pattern.compile("[\\p{L}\\p{N}]");

    private final IRightHandConfigService configService;

    public Limits current() {
        return new Limits(
                read("script_series_max_chars", 100_000), read("script_episode_max_chars", 10_000), MOVIE_MAX_CHARS);
    }

    private int read(String key, int defaultValue) {
        String value = configService.getConfigValue(CATEGORY, key);
        if (value == null || value.isBlank()) {
            return defaultValue;
        }
        try {
            int parsed = Integer.parseInt(value.trim());
            if (parsed > 0 && parsed <= MAX_CONFIGURED_CHARS) {
                return parsed;
            }
        } catch (NumberFormatException ignored) {
        }
        log.warn(Messages.get("log.application_core.script.service.script_limits_service.1", key));
        return defaultValue;
    }

    public static int countChars(String text) {
        if (text == null) {
            return 0;
        }
        return (int) LETTER_OR_NUMBER
                .matcher(LINE_BREAK.matcher(text).replaceAll(""))
                .results()
                .count();
    }

    public static void validate(String text, int maxChars, String label) {
        if (countChars(text) > maxChars) {
            throw new ServiceException(Messages.get("error.application_core.script.service.script_limits_service.1"));
        }
    }

    public record Limits(int seriesMaxChars, int episodeMaxChars, int movieMaxChars) {}
}
