package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.ShareRepository;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertDoesNotThrow;
import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;

class AssetContentAccessServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final String TOKEN = "a".repeat(43);
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");
    private static final Id OTHER_CANVAS_ID = Id.of("33333333-3333-3333-3333-333333333333");

    private final MutableClock clock = new MutableClock(NOW);
    private final Shares shares = new Shares();
    private final AssetContentAccessService service = new AssetContentAccessService(shares, clock);

    @Test
    void authenticatedCallersReadAnyAsset() {
        assertDoesNotThrow(() -> service.requireReadable(asset(CANVAS_ID), null, true));
        assertDoesNotThrow(() -> service.requireReadable(asset(null), "unknown", true));
    }

    @Test
    void anonymousCallersNeedAShareToken() {
        assertEquals(CommunalErrorCode.UNAUTHENTICATED,
                assertThrows(BizException.class, () -> service.requireReadable(asset(CANVAS_ID), null, false))
                        .errorCode());
        assertEquals(CommunalErrorCode.UNAUTHENTICATED,
                assertThrows(BizException.class, () -> service.requireReadable(asset(CANVAS_ID), " ", false))
                        .errorCode());
    }

    @Test
    void anonymousCallersNeedAKnownAndUnexpiredShare() {
        assertEquals(CommunalErrorCode.UNAUTHENTICATED,
                assertThrows(BizException.class, () -> service.requireReadable(asset(CANVAS_ID), TOKEN, false))
                        .errorCode());

        shares.save(share(CANVAS_ID, CanvasShareField.all(), NOW.plusSeconds(60)));
        clock.advance(Duration.ofSeconds(60));
        assertEquals(CommunalErrorCode.UNAUTHENTICATED,
                assertThrows(BizException.class, () -> service.requireReadable(asset(CANVAS_ID), TOKEN, false))
                        .errorCode());
    }

    @Test
    void aShareOfTheOwningCanvasMakesItsAssetReadable() {
        shares.save(share(CANVAS_ID, CanvasShareField.all(), null));

        assertDoesNotThrow(() -> service.requireReadable(asset(CANVAS_ID), TOKEN, false));
    }

    @Test
    void assetsOfAnotherCanvasStayForbidden() {
        shares.save(share(CANVAS_ID, CanvasShareField.all(), null));

        assertEquals(CommunalErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.requireReadable(asset(OTHER_CANVAS_ID), TOKEN, false))
                        .errorCode());
        assertEquals(CommunalErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.requireReadable(asset(null), TOKEN, false))
                        .errorCode());
    }

    @Test
    void aShareWithoutNodesDoesNotExposeAssets() {
        shares.save(share(CANVAS_ID, Set.of(CanvasShareField.TITLE), null));

        assertEquals(CommunalErrorCode.FORBIDDEN,
                assertThrows(BizException.class, () -> service.requireReadable(asset(CANVAS_ID), TOKEN, false))
                        .errorCode());
    }

    private static MediaAsset asset(Id canvasId) {
        return new MediaAsset(Id.generate(), null, canvasId, "memory://assets/a.png", "image/png", 4L,
                null, null, null, null, NOW);
    }

    private static CanvasShare share(Id canvasId, Set<CanvasShareField> fields, Instant expiresAt) {
        return new CanvasShare(Id.generate(), canvasId, TOKEN, NOW, expiresAt, fields);
    }

    private static final class Shares implements ShareRepository {

        private final Map<String, CanvasShare> byToken = new LinkedHashMap<>();

        @Override
        public void save(CanvasShare share) {
            byToken.put(share.token(), share);
        }

        @Override
        public Optional<CanvasShare> findByToken(String token) {
            return Optional.ofNullable(byToken.get(token));
        }

        @Override
        public List<CanvasShare> findByCanvas(Id canvasId) {
            List<CanvasShare> found = new ArrayList<>();
            for (CanvasShare share : byToken.values()) {
                if (canvasId.equals(share.canvasId())) {
                    found.add(share);
                }
            }
            return found;
        }

        @Override
        public boolean revoke(Id shareId) {
            return byToken.values().removeIf(share -> shareId.equals(share.shareId()));
        }
    }

    private static final class MutableClock extends Clock {

        private Instant instant;

        private MutableClock(Instant instant) {
            this.instant = instant;
        }

        void advance(Duration duration) {
            instant = instant.plus(duration);
        }

        @Override
        public ZoneId getZone() {
            return ZoneOffset.UTC;
        }

        @Override
        public Clock withZone(ZoneId zone) {
            return this;
        }

        @Override
        public Instant instant() {
            return instant;
        }
    }
}
