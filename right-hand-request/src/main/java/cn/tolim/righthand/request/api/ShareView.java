package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.canvas.CanvasShare;

public record ShareView(String shareId, String canvasId, String token, String createdAt, String expiresAt) {

    public static ShareView of(CanvasShare share) {
        return new ShareView(share.shareId().value(), share.canvasId().value(), share.token(),
                share.createdAt().toString(), share.expiresAt() == null ? null : share.expiresAt().toString());
    }
}
