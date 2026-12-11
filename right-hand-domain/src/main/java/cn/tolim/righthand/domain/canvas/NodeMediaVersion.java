package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record NodeMediaVersion(Id mediaVersionId, Id canvasId, Id nodeId, Id assetId, String mediaType,
                               int version, String createdBy, Instant createdAt) {

    public static final int MAX_MEDIA_TYPE_LENGTH = 120;
    public static final int MAX_CREATED_BY_LENGTH = 128;

    public NodeMediaVersion {
        Validate.notNull(mediaVersionId, "mediaVersionId");
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        Validate.notNull(assetId, "assetId");
        Validate.notBlank(mediaType, "mediaType");
        Validate.lengthBetween(mediaType, "mediaType", 1, MAX_MEDIA_TYPE_LENGTH);
        Validate.range(version, "version", 1, Integer.MAX_VALUE);
        if (createdBy != null) {
            Validate.lengthBetween(createdBy, "createdBy", 1, MAX_CREATED_BY_LENGTH);
        }
        Validate.notNull(createdAt, "createdAt");
    }
}
