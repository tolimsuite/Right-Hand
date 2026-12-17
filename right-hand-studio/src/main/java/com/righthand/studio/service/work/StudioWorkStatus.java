package com.righthand.studio.service.work;

import com.righthand.support.error.ValidationException;

public enum StudioWorkStatus {
    DRAFT,
    IN_PROGRESS,
    COMPLETED;

    public static StudioWorkStatus parse(String value) {
        try {
            return StudioWorkStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new ValidationException(
                    "INVALID_STUDIO_STATUS", "status must be one of DRAFT, IN_PROGRESS, COMPLETED.");
        }
    }
}
