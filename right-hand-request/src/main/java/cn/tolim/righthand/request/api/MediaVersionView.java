package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.canvas.NodeMediaVersion;

public record MediaVersionView(String mediaVersionId, String canvasId, String nodeId, String assetId,
                               String mediaType, int version, String createdBy, String createdAt) {

    public static MediaVersionView of(NodeMediaVersion version) {
        return new MediaVersionView(version.mediaVersionId().value(), version.canvasId().value(),
                version.nodeId().value(), version.assetId().value(), version.mediaType(), version.version(),
                version.createdBy(), version.createdAt().toString());
    }
}
