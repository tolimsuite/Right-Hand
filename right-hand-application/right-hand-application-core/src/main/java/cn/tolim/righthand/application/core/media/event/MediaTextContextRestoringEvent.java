package cn.tolim.righthand.application.core.media.event;

import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;

public record MediaTextContextRestoringEvent(MediaTextGenerateRequest request) {
    @Override
    public String toString() {
        return "MediaTextContextRestoringEvent[body=redacted]";
    }
}
