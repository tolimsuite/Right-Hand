package cn.tolim.righthand.application.core.rps.model;

public record StoryboardSceneContext(
        Long storyboardId, Long sceneAssetId, String sceneName, String sceneDescription, String referenceImageName) {}
