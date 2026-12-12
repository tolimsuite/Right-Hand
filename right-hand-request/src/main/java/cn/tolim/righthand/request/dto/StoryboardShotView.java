package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.storyboard.StoryboardShot;

public record StoryboardShotView(String shotId, String sceneId, int ordinal, String prompt, long durationMs,
                                 String referenceAssetId, String referenceUri, String status,
                                 String createdAt, String updatedAt) {

    public static StoryboardShotView of(StoryboardShot shot) {
        return new StoryboardShotView(shot.shotId().value(), shot.sceneId().value(), shot.ordinal(),
                shot.prompt(), shot.durationMs(),
                shot.referenceAssetId() == null ? null : shot.referenceAssetId().value(),
                shot.referenceUri(), shot.status().wireValue(), shot.createdAt().toString(),
                shot.updatedAt().toString());
    }
}
