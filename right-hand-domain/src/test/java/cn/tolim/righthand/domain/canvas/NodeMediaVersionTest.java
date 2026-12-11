package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;

class NodeMediaVersionTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");

    @Test
    void keepsTheVersionMetadata() {
        Id versionId = Id.generate();
        NodeMediaVersion version = new NodeMediaVersion(versionId, Id.generate(), Id.generate(), Id.generate(),
                "image/png", 3, "author", CREATED_AT);

        assertEquals(versionId, version.mediaVersionId());
        assertEquals("image/png", version.mediaType());
        assertEquals(3, version.version());
        assertEquals("author", version.createdBy());
        assertEquals(CREATED_AT, version.createdAt());
    }

    @Test
    void acceptsAMissingCreator() {
        NodeMediaVersion version = new NodeMediaVersion(Id.generate(), Id.generate(), Id.generate(), Id.generate(),
                "image/png", 1, null, CREATED_AT);

        assertNull(version.createdBy());
    }

    @Test
    void rejectsMissingIdentifiersMediaTypeOrInstant() {
        Id versionId = Id.generate();
        Id canvasId = Id.generate();
        Id nodeId = Id.generate();
        Id assetId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(null, canvasId, nodeId, assetId, "image/png", 1, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, null, nodeId, assetId, "image/png", 1, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, null, assetId, "image/png", 1, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, null, "image/png", 1, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, assetId, " ", 1, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, assetId, "image/png", 1, null,
                        null)).errorCode());
    }

    @Test
    void rejectsAVersionBelowOneOrAnOverlongCreator() {
        Id versionId = Id.generate();
        Id canvasId = Id.generate();
        Id nodeId = Id.generate();
        Id assetId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, assetId, "image/png", 0, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, assetId, "m".repeat(121), 1, null,
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, assetId, "image/png", 1, "",
                        CREATED_AT)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new NodeMediaVersion(versionId, canvasId, nodeId, assetId, "image/png", 1, "c".repeat(129),
                        CREATED_AT)).errorCode());
    }
}
