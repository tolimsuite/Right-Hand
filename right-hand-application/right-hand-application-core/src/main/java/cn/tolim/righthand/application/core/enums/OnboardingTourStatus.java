package cn.tolim.righthand.application.core.enums;

import lombok.AllArgsConstructor;
import lombok.Getter;

@Getter
@AllArgsConstructor
public enum OnboardingTourStatus {
    COMPLETED("completed"),

    SKIPPED("skipped"),

    IN_PROGRESS("in_progress");

    private final String code;

    public static OnboardingTourStatus fromCode(String code) {
        if (code == null) {
            return null;
        }
        for (OnboardingTourStatus s : values()) {
            if (s.code.equals(code)) {
                return s;
            }
        }
        return null;
    }

    public int getPriority() {
        switch (this) {
            case COMPLETED:
                return 3;
            case SKIPPED:
                return 2;
            case IN_PROGRESS:
                return 1;
            default:
                return 0;
        }
    }
}
