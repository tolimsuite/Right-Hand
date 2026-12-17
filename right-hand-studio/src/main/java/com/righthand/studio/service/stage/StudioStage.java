package com.righthand.studio.service.stage;

import com.righthand.support.error.ValidationException;

public enum StudioStage {
    GLOBAL_SETTING,
    STORY_SCRIPT,
    SCENE_CHARACTER,
    STORYBOARD_SCRIPT,
    STORYBOARD_VIDEO,
    DUBBING,
    PREVIEW;

    public static StudioStage parse(String value) {
        if (value == null) {
            throw invalidStage();
        }
        try {
            return StudioStage.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw invalidStage();
        }
    }

    private static ValidationException invalidStage() {
        return new ValidationException(
                "INVALID_STUDIO_STAGE", "stage must be one of the seven studio production stages.");
    }
}
