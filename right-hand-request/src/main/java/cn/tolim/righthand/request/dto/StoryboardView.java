package cn.tolim.righthand.request.dto;

import cn.tolim.righthand.domain.storyboard.Storyboard;

public record StoryboardView(String storyboardId, String canvasId, String title, String status,
                             String createdAt, String updatedAt) {

    public static StoryboardView of(Storyboard storyboard) {
        return new StoryboardView(storyboard.storyboardId().value(), storyboard.canvasId().value(),
                storyboard.title(), storyboard.status().wireValue(), storyboard.createdAt().toString(),
                storyboard.updatedAt().toString());
    }
}
