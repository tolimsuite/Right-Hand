package cn.tolim.righthand.canvas.transfer;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasDocumentRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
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
import java.util.Base64;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import cn.tolim.righthand.canvas.error.CanvasErrorCode;

class CanvasShareServiceTest {

    private static final Instant NOW = Instant.parse("2026-12-11T00:00:00Z");
    private static final Id CANVAS_ID = Id.of("22222222-2222-2222-2222-222222222222");

    private final MutableClock clock = new MutableClock(NOW);
    private final Canvases canvases = new Canvases();
    private final Shares shares = new Shares();
    private final CanvasShareService service = new CanvasShareService(canvases, shares, canvases, clock);

    @Test
    void createIssuesAUrlSafeTokenOfThirtyTwoRandomBytes() {
        canvases.store(new Canvas(CANVAS_ID, 3, List.of(), List.of()));

        CanvasShare share = service.create(CANVAS_ID, null, CanvasShareField.all());

        assertTrue(share.token().matches("^[A-Za-z0-9_-]{43}$"), share.token());
        assertEquals(32, Base64.getUrlDecoder().decode(share.token()).length);
        assertEquals(CANVAS_ID, share.canvasId());
        assertEquals(NOW, share.createdAt());
        assertNull(share.expiresAt());
        assertEquals(CanvasShareField.all(), share.fields());
        assertEquals(Optional.of(share), shares.findByToken(share.token()));
    }

    @Test
    void createStoresTheRequestedFieldWhitelist() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        CanvasShare share = service.create(CANVAS_ID, null,
                Set.of(CanvasShareField.VIEWPORT, CanvasShareField.EDGES));

        assertEquals(Set.of(CanvasShareField.VIEWPORT, CanvasShareField.EDGES), share.fields());
        assertEquals(Set.of(CanvasShareField.VIEWPORT, CanvasShareField.EDGES),
                shares.findByToken(share.token()).orElseThrow().fields());
    }

    @Test
    void createRejectsAMissingOrEmptyFieldWhitelist() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.create(CANVAS_ID, null, null)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.create(CANVAS_ID, null, Set.of())).errorCode());
        assertTrue(shares.findByCanvas(CANVAS_ID).isEmpty());
    }

    @Test
    void createIssuesADistinctTokenPerShare() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        CanvasShare first = service.create(CANVAS_ID, null, CanvasShareField.all());
        CanvasShare second = service.create(CANVAS_ID, null, CanvasShareField.all());

        assertFalse(first.token().equals(second.token()));
        assertFalse(first.shareId().equals(second.shareId()));
    }

    @Test
    void createStoresAnExpiryWhenSecondsArePositive() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        CanvasShare share = service.create(CANVAS_ID, 3600L, CanvasShareField.all());

        assertEquals(NOW.plusSeconds(3600), share.expiresAt());
    }

    @Test
    void createRejectsNonPositiveExpirySeconds() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, 0L, CanvasShareField.all())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, -60L, CanvasShareField.all())).errorCode());
        assertTrue(shares.findByCanvas(CANVAS_ID).isEmpty());
    }

    @Test
    void createAcceptsThirtyDaysAndRejectsLongerExpiries() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        long thirtyDays = Duration.ofDays(30).toSeconds();

        assertEquals(NOW.plusSeconds(thirtyDays),
                service.create(CANVAS_ID, thirtyDays, CanvasShareField.all()).expiresAt());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, thirtyDays + 1, CanvasShareField.all())).errorCode());
    }

    @Test
    void createFailsForAMissingCanvas() {
        BizException exception = assertThrows(BizException.class,
                () -> service.create(CANVAS_ID, null, CanvasShareField.all()));

        assertEquals(CommunalErrorCode.NOT_FOUND, exception.errorCode());
        assertTrue(shares.findByCanvas(CANVAS_ID).isEmpty());
    }

    @Test
    void listReturnsTheSharesOfTheCanvas() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        CanvasShare share = service.create(CANVAS_ID, null, CanvasShareField.all());

        assertEquals(List.of(share), service.list(CANVAS_ID));
        assertEquals(CommunalErrorCode.NOT_FOUND,
                assertThrows(BizException.class, () -> service.list(Id.generate())).errorCode());
    }

    @Test
    void resolveReturnsTheCanvasAndItsDocument() {
        Canvas canvas = new Canvas(CANVAS_ID, 7, List.of(), List.of());
        canvases.store(canvas);
        canvases.store(CANVAS_ID, new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 3)));
        CanvasShare share = service.create(CANVAS_ID, null, CanvasShareField.all());

        CanvasShareService.ResolvedShare resolved = service.resolve(share.token());

        assertEquals(share, resolved.share());
        assertEquals(canvas, resolved.canvas());
        assertEquals("Board", resolved.document().title());
        assertEquals(3, resolved.document().viewport().get("zoom"));
    }

    @Test
    void resolveFallsBackToTheDefaultDocument() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        CanvasShare share = service.create(CANVAS_ID, null, CanvasShareField.all());

        CanvasDocument document = service.resolve(share.token()).document();

        assertNull(document.title());
        assertEquals(1, document.viewport().get("zoom"));
    }

    @Test
    void resolveRejectsAnUnknownToken() {
        assertEquals(CommunalErrorCode.NOT_FOUND,
                assertThrows(BizException.class, () -> service.resolve("a".repeat(43))).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT,
                assertThrows(BizException.class, () -> service.resolve(" ")).errorCode());
    }

    @Test
    void resolveRejectsAnExpiredShare() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        CanvasShare share = service.create(CANVAS_ID, 60L, CanvasShareField.all());
        clock.advance(Duration.ofSeconds(60));

        BizException exception = assertThrows(BizException.class, () -> service.resolve(share.token()));

        assertEquals(CanvasErrorCode.SHARE_EXPIRED, exception.errorCode());
        assertEquals(List.of(share.shareId().value()), exception.arguments());
    }

    @Test
    void revokeReportsWhetherTheShareWasRemoved() {
        canvases.store(new Canvas(CANVAS_ID, 0, List.of(), List.of()));
        CanvasShare share = service.create(CANVAS_ID, null, CanvasShareField.all());

        assertTrue(service.revoke(share.shareId()));
        assertFalse(service.revoke(share.shareId()));
        assertTrue(service.list(CANVAS_ID).isEmpty());
    }

    private static final class Canvases implements CanvasRepository, CanvasDocumentRepository {

        private final Map<Id, Canvas> canvases = new LinkedHashMap<>();
        private final Map<Id, CanvasDocument> documents = new LinkedHashMap<>();

        @Override
        public Optional<Canvas> findById(Id canvasId) {
            return Optional.ofNullable(canvases.get(canvasId));
        }

        @Override
        public List<Canvas> findAll(int limit, int offset) {
            return List.copyOf(canvases.values());
        }

        @Override
        public long count() {
            return canvases.size();
        }

        @Override
        public void save(Canvas canvas, long expectedVersion) {
            canvases.put(canvas.id(), canvas);
        }

        @Override
        public void delete(Id canvasId) {
            canvases.remove(canvasId);
        }

        @Override
        public Optional<CanvasDocument> findByCanvasId(Id canvasId) {
            return Optional.ofNullable(documents.get(canvasId));
        }

        @Override
        public void save(Id canvasId, CanvasDocument document, long expectedVersion) {
            documents.put(canvasId, document);
        }

        void store(Canvas canvas) {
            canvases.put(canvas.id(), canvas);
        }

        void store(Id canvasId, CanvasDocument document) {
            documents.put(canvasId, document);
        }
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
