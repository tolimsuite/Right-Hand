package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record Storyboard(Id storyboardId, Id canvasId, String title, StoryboardStatus status,
                         Instant createdAt, Instant updatedAt) {

    public static final int MAX_TITLE_LENGTH = 120;

    public Storyboard {
        Validate.notNull(storyboardId, "storyboardId");
        Validate.notNull(canvasId, "canvasId");
        Validate.notBlank(title, "title");
        Validate.lengthBetween(title, "title", 1, MAX_TITLE_LENGTH);
        Validate.notNull(status, "status");
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public Storyboard renamed(String newTitle, StoryboardStatus newStatus, Instant at) {
        return new Storyboard(storyboardId, canvasId, newTitle, newStatus, createdAt, at);
    }
}
