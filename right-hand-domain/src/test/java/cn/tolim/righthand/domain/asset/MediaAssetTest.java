package cn.tolim.righthand.domain.asset;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class MediaAssetTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String SHA256 = "a".repeat(64);

    private static MediaAsset asset() {
        return new MediaAsset(Id.generate(), null, null, "file:///assets/a.png", "image/png",
                1024L, null, null, null, null, CREATED_AT);
    }

    @Test
    void createsAssetWithOptionalFieldsAbsent() {
        Id assetId = Id.generate();
        MediaAsset asset = new MediaAsset(assetId, null, null, "file:///assets/a.png", "image/png",
                0L, null, null, null, null, CREATED_AT);
        assertEquals(assetId, asset.assetId());
        assertNull(asset.taskId());
        assertNull(asset.canvasId());
        assertEquals("file:///assets/a.png", asset.uri());
        assertEquals("image/png", asset.mediaType());
        assertEquals(0L, asset.sizeBytes());
        assertNull(asset.width());
        assertNull(asset.height());
        assertNull(asset.durationMillis());
        assertNull(asset.sha256());
        assertEquals(CREATED_AT, asset.createdAt());
    }

    @Test
    void createsAssetWithAllFieldsPresent() {
        Id assetId = Id.generate();
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        MediaAsset asset = new MediaAsset(assetId, taskId, canvasId, "file:///assets/v.mp4", "video/mp4",
                2048L, 640, 480, 1500L, SHA256, CREATED_AT);
        assertEquals(taskId, asset.taskId());
        assertEquals(canvasId, asset.canvasId());
        assertEquals(640, asset.width());
        assertEquals(480, asset.height());
        assertEquals(1500L, asset.durationMillis());
        assertEquals(SHA256, asset.sha256());
    }

    @Test
    void rejectsBlankUriAndMediaType() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, " ", "image/png",
                        0L, null, null, null, null, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", null,
                        0L, null, null, null, null, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsMissingIdentityAndTimestamp() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(null, null, null, "file:///a.png", "image/png",
                        0L, null, null, null, null, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, null, null, null, null, null)).errorCode());
    }

    @Test
    void rejectsNegativeSize() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        -1L, null, null, null, null, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsNegativeDimensionsAndDuration() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, -1, null, null, null, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, null, -1, null, null, CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, null, null, -1L, null, CREATED_AT)).errorCode());
    }

    @Test
    void rejectsMalformedSha256() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, null, null, null, SHA256.toUpperCase(), CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, null, null, null, "a".repeat(63), CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new MediaAsset(Id.generate(), null, null, "file:///a.png", "image/png",
                        0L, null, null, null, "g".repeat(64), CREATED_AT)).errorCode());
    }

    @Test
    void comparesByValueAndPrintsIdentity() {
        Id assetId = Id.generate();
        MediaAsset asset = new MediaAsset(assetId, null, null, "file:///assets/a.png", "image/png",
                1024L, null, null, null, null, CREATED_AT);
        MediaAsset same = new MediaAsset(assetId, null, null, "file:///assets/a.png", "image/png",
                1024L, null, null, null, null, CREATED_AT);
        MediaAsset other = new MediaAsset(Id.generate(), null, null, "file:///assets/b.png", "image/png",
                1024L, null, null, null, null, CREATED_AT);
        assertEquals(asset, same);
        assertEquals(asset.hashCode(), same.hashCode());
        assertNotEquals(asset, other);
        assertNotEquals(asset, asset());
        assertTrue(asset.toString().contains(assetId.value()));
        assertTrue(asset.toString().contains("image/png"));
        assertFalse(asset.toString().isBlank());
    }
}
