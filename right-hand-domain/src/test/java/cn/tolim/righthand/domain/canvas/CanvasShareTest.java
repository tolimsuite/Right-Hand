package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import org.junit.jupiter.api.Test;

import java.time.Instant;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class CanvasShareTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String TOKEN = "a".repeat(43);

    @Test
    void buildsAShareWithoutAnExpiry() {
        CanvasShare share = new CanvasShare(Id.generate(), Id.generate(), TOKEN, CREATED_AT, null,
                CanvasShareField.all());

        assertEquals(TOKEN, share.token());
        assertEquals(CREATED_AT, share.createdAt());
        assertNull(share.expiresAt());
        assertFalse(share.expiredAt(Instant.parse("2030-01-01T00:00:00Z")));
    }

    @Test
    void reportsExpiryOnceTheInstantIsReached() {
        Instant expiresAt = CREATED_AT.plusSeconds(3600);
        CanvasShare share = new CanvasShare(Id.generate(), Id.generate(), TOKEN, CREATED_AT, expiresAt,
                CanvasShareField.all());

        assertFalse(share.expiredAt(expiresAt.minusSeconds(1)));
        assertTrue(share.expiredAt(expiresAt));
        assertTrue(share.expiredAt(expiresAt.plusSeconds(1)));
    }

    @Test
    void keepsTheFieldWhitelistImmutable() {
        Set<CanvasShareField> requested = Set.of(CanvasShareField.NODES, CanvasShareField.EDGES);
        CanvasShare share = new CanvasShare(Id.generate(), Id.generate(), TOKEN, CREATED_AT, null, requested);

        assertEquals(requested, share.fields());
        assertTrue(share.exposes(CanvasShareField.NODES));
        assertFalse(share.exposes(CanvasShareField.TITLE));
        assertThrows(UnsupportedOperationException.class, () -> share.fields().add(CanvasShareField.TITLE));
    }

    @Test
    void rejectsMissingIdentifiersOrCreationInstant() {
        Id shareId = Id.generate();
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(null, canvasId, TOKEN, CREATED_AT, null, CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, null, TOKEN, CREATED_AT, null, CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, TOKEN, null, null, CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, TOKEN, CREATED_AT, null, CanvasShareField.all())
                        .expiredAt(null)).errorCode());
    }

    @Test
    void rejectsAMissingOrEmptyFieldWhitelist() {
        Id shareId = Id.generate();
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, TOKEN, CREATED_AT, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, TOKEN, CREATED_AT, null, Set.of())).errorCode());
    }

    @Test
    void rejectsTokensThatAreNotUrlSafeBase64OfThirtyTwoBytes() {
        Id shareId = Id.generate();
        Id canvasId = Id.generate();

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, null, CREATED_AT, null, CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, "", CREATED_AT, null, CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, "a".repeat(42), CREATED_AT, null,
                        CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, TOKEN + "=", CREATED_AT, null,
                        CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, "a".repeat(43) + "\n", CREATED_AT, null,
                        CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> new CanvasShare(shareId, canvasId, "a".repeat(42) + "/", CREATED_AT, null,
                        CanvasShareField.all())).errorCode());
    }
}
