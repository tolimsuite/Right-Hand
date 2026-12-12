package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;

import java.util.List;
import java.util.Map;

public record StoryboardSceneView(String sceneId, String storyboardId, int ordinal, String title,
                                  String summary, Map<String, Object> shotJson, List<StoryboardShotView> shots,
                                  String createdAt, String updatedAt) {

    public static StoryboardSceneView of(StoryboardScene scene, List<StoryboardShot> shots) {
        return new StoryboardSceneView(scene.sceneId().value(), scene.storyboardId().value(), scene.ordinal(),
                scene.title(), scene.summary(), scene.shotJson(),
                shots.stream().map(StoryboardShotView::of).toList(),
                scene.createdAt().toString(), scene.updatedAt().toString());
    }
}
