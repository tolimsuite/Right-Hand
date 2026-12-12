package cn.tolim.righthand.domain.world;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;

public record WorldScene(Id worldSceneId, Id canvasId, String name, Map<String, Object> sceneJson,
                         Id storyboardSceneId, Instant createdAt, Instant updatedAt) {

    public static final int MAX_NAME_LENGTH = 120;

    public WorldScene {
        Validate.notNull(worldSceneId, "worldSceneId");
        Validate.notNull(canvasId, "canvasId");
        Validate.notBlank(name, "name");
        Validate.lengthBetween(name, "name", 1, MAX_NAME_LENGTH);
        Validate.notNull(sceneJson, "sceneJson");
        sceneJson = Collections.unmodifiableMap(new LinkedHashMap<>(sceneJson));
        Validate.notNull(createdAt, "createdAt");
        Validate.notNull(updatedAt, "updatedAt");
        Validate.isTrue(!updatedAt.isBefore(createdAt), CommunalErrorCode.INVALID_ARGUMENT, "updatedAt");
    }

    public WorldScene revised(String newName, Map<String, Object> newSceneJson, Id newStoryboardSceneId,
                              Instant at) {
        return new WorldScene(worldSceneId, canvasId, newName, newSceneJson, newStoryboardSceneId, createdAt, at);
    }
}
