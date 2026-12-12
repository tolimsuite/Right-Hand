package cn.tolim.righthand.domain.storyboard;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record StoryboardScene(Id sceneId, Id storyboardId, int ordinal, String title, String summary,
                              Map<String, Object> shotJson, Instant createdAt, Instant updatedAt) {

    public static final int MAX_TITLE_LENGTH = 160;
    public static final int MAX_SUMMARY_LENGTH = 2000;

    public StoryboardScene {
        Validate.notNull(sceneId, "sceneId");
        Validate.notNull(storyboardId, "storyboardId");
        Validate.range(ordinal, "ordinal", 0, Integer.MAX_VALUE);
        Validate.notBlank(title, "title");
        Validate.lengthBetween(title, "title", 1, MAX_TITLE_LENGTH);
        if (summary != null) {
            Validate.lengthBetween(summary, "summary", 1, MAX_SUMMARY_LENGTH);
        }
        Validate.notNull(shotJson, "shotJson");
        shotJson = Collections.unmodifiableMap(new LinkedHashMap<>(shotJson));
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public StoryboardScene revised(String newTitle, String newSummary, Map<String, Object> newShotJson,
                                   Instant at) {
        return new StoryboardScene(sceneId, storyboardId, ordinal, newTitle, newSummary, newShotJson, createdAt, at);
    }
}
