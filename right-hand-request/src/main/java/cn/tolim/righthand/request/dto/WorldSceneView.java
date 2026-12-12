package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.world.WorldScene;

import java.util.Map;

public record WorldSceneView(String worldSceneId, String canvasId, String name, Map<String, Object> sceneJson,
                             String storyboardSceneId, String createdAt, String updatedAt) {

    public static WorldSceneView of(WorldScene scene) {
        return new WorldSceneView(scene.worldSceneId().value(), scene.canvasId().value(), scene.name(),
                scene.sceneJson(), scene.storyboardSceneId() == null ? null : scene.storyboardSceneId().value(),
                scene.createdAt().toString(), scene.updatedAt().toString());
    }
}
