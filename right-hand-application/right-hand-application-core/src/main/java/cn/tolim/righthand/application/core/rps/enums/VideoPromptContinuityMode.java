package cn.tolim.righthand.application.core.rps.enums;

import cn.hutool.core.util.StrUtil;
import java.util.Arrays;
import java.util.Optional;
import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum VideoPromptContinuityMode {
    NONE("none"),
    PREVIOUS_PROMPT("previous_prompt");

    private final String value;

    public static Optional<VideoPromptContinuityMode> fromValue(String value) {
        if (StrUtil.isBlank(value)) {
            return Optional.of(NONE);
        }
        String normalized = value.trim();
        return Arrays.stream(values())
                .filter(mode -> mode.value.equalsIgnoreCase(normalized))
                .findFirst();
    }
}
