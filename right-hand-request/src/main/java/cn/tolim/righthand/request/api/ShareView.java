package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;

import java.util.List;

public record ShareView(String shareId, String canvasId, String token, String createdAt, String expiresAt,
                        List<String> fields) {

    public static ShareView of(CanvasShare share) {
        return new ShareView(share.shareId().value(), share.canvasId().value(), share.token(),
                share.createdAt().toString(), share.expiresAt() == null ? null : share.expiresAt().toString(),
                share.fields().stream().sorted().map(CanvasShareField::wireValue).toList());
    }
}
