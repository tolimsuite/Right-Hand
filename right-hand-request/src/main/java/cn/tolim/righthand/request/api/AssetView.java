package cn.tolim.righthand.request.api;

import cn.tolim.righthand.domain.asset.MediaAsset;

public record AssetView(String assetId, String uri, String mediaType, long sizeBytes, Integer width,
                        Integer height, Long durationMillis, String sha256, String createdAt) {

    public static AssetView of(MediaAsset asset) {
        return new AssetView(asset.assetId().value(), asset.uri(), asset.mediaType(), asset.sizeBytes(),
                asset.width(), asset.height(), asset.durationMillis(), asset.sha256(),
                asset.createdAt().toString());
    }
}
