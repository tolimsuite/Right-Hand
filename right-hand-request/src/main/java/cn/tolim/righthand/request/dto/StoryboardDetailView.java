package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.storyboard.Storyboard;
import cn.tolim.righthand.domain.storyboard.StoryboardScene;
import cn.tolim.righthand.domain.storyboard.StoryboardShot;

import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;

public record StoryboardDetailView(String storyboardId, String canvasId, String title, String status,
                                   List<StoryboardSceneView> scenes, String createdAt, String updatedAt) {

    public static StoryboardDetailView of(Storyboard storyboard, List<StoryboardScene> scenes,
                                          List<StoryboardShot> shots) {
        Map<String, List<StoryboardShot>> shotsByScene = shots.stream()
                .collect(Collectors.groupingBy(shot -> shot.sceneId().value()));
        return new StoryboardDetailView(storyboard.storyboardId().value(), storyboard.canvasId().value(),
                storyboard.title(), storyboard.status().wireValue(),
                scenes.stream()
                        .map(scene -> StoryboardSceneView.of(scene,
                                shotsByScene.getOrDefault(scene.sceneId().value(), List.of())))
                        .toList(),
                storyboard.createdAt().toString(), storyboard.updatedAt().toString());
    }
}
