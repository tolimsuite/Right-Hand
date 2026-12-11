package cn.tolim.righthand.domain.asset;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.regex.Pattern;

public record MediaAsset(Id assetId, Id taskId, Id canvasId, String uri, String mediaType,
                         long sizeBytes, Integer width, Integer height, Long durationMillis,
                         String sha256, Instant createdAt) {

    private static final Pattern SHA256_HEX = Pattern.compile("^[a-f0-9]{64}$");

    public MediaAsset {
        Validate.notNull(assetId, "assetId");
        Validate.notBlank(uri, "uri");
        Validate.notBlank(mediaType, "mediaType");
        Validate.range(sizeBytes, "sizeBytes", 0, Long.MAX_VALUE);
        Validate.isTrue(width == null || width >= 0, CommunalErrorCode.INVALID_ARGUMENT, "width");
        Validate.isTrue(height == null || height >= 0, CommunalErrorCode.INVALID_ARGUMENT, "height");
        Validate.isTrue(durationMillis == null || durationMillis >= 0,
                CommunalErrorCode.INVALID_ARGUMENT, "durationMillis");
        Validate.isTrue(sha256 == null || SHA256_HEX.matcher(sha256).matches(),
                CommunalErrorCode.INVALID_ARGUMENT, "sha256");
        Validate.notNull(createdAt, "createdAt");
    }
}
