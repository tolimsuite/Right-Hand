package cn.tolim.righthand.canvas.lease;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;
import org.junit.jupiter.api.Test;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.time.ZoneId;
import java.time.ZoneOffset;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.Callable;
import java.util.concurrent.CyclicBarrier;
import java.util.concurrent.ExecutorService;
import java.util.concurrent.Executors;
import java.util.concurrent.Future;
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditLeaseServiceTest {

    private static final Duration TTL = Duration.ofSeconds(30);

    private final Id canvasId = Id.generate();
    private final Id nodeId = Id.generate();
    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-02T03:04:05Z"));
    private final InMemoryLeaseRepository leaseRepository = new InMemoryLeaseRepository();
    private final InMemoryCanvasRepository canvasRepository = new InMemoryCanvasRepository();
    private final EditLeaseService service = new EditLeaseService(leaseRepository, canvasRepository, clock);

    @Test
    void acquireGrantsTokenForFreeNode() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));

        EditLeaseService.LeaseGrant granted = service.acquire(canvasId, nodeId, "session-a", TTL);

        assertTrue(granted.token().length() >= 8);
        assertEquals(nodeId, granted.nodeId());
        assertEquals(clock.instant().plus(TTL), granted.expiresAt());
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void acquireRejectsALeaseHeldByAnotherEditor() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        service.acquire(canvasId, nodeId, "session-a", TTL);

        BizException exception = assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-b", TTL));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
        assertEquals(List.of(nodeId.value(), "session-a"), exception.arguments());
    }

    @Test
    void acquireByTheSameHolderKeepsItsToken() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        EditLeaseService.LeaseGrant first = service.acquire(canvasId, nodeId, "session-a", TTL);

        EditLeaseService.LeaseGrant second = service.acquire(canvasId, nodeId, "session-a", TTL);

        assertEquals(first.token(), second.token());
        assertEquals(first.expiresAt(), second.expiresAt());
    }

    @Test
    void acquireRejectsAnUnknownCanvas() {
        BizException exception = assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-a", TTL));

        assertEquals(CanvasErrorCode.CANVAS_NOT_FOUND, exception.errorCode());
        assertTrue(leaseRepository.find(canvasId, nodeId).isEmpty());
    }

    @Test
    void renewExtendsAnActiveLease() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        clock.advance(Duration.ofSeconds(20));
        EditLeaseService.LeaseGrant renewed = service.renew(canvasId, nodeId, token, "session-a", TTL);

        assertEquals(clock.instant().plus(TTL), renewed.expiresAt());
        clock.advance(Duration.ofSeconds(20));
        assertTrue(service.isLeased(canvasId, nodeId));
        clock.advance(Duration.ofSeconds(15));
        assertFalse(service.isLeased(canvasId, nodeId));
    }

    @Test
    void renewRejectsAnUnknownLease() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));

        BizException exception = assertThrows(BizException.class,
                () -> service.renew(canvasId, nodeId, "not-a-lease", "session-a", TTL));

        assertEquals(CanvasErrorCode.LEASE_NOT_FOUND, exception.errorCode());
    }

    @Test
    void renewRejectsAnExpiredLease() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        clock.advance(TTL);

        BizException exception = assertThrows(BizException.class,
                () -> service.renew(canvasId, nodeId, token, "session-a", TTL));

        assertEquals(CanvasErrorCode.LEASE_EXPIRED, exception.errorCode());
        assertFalse(service.isLeased(canvasId, nodeId));
    }

    @Test
    void renewRejectsAForeignToken() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        grantedToken("session-a");

        BizException exception = assertThrows(BizException.class,
                () -> service.renew(canvasId, nodeId, "not-a-lease", "session-a", TTL));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
    }

    @Test
    void renewRejectsAnotherEditorEvenWithTheToken() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        BizException exception = assertThrows(BizException.class,
                () -> service.renew(canvasId, nodeId, token, "session-b", TTL));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
        assertEquals(List.of(nodeId.value(), "session-a"), exception.arguments());
    }

    @Test
    void releaseRemovesTheLease() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        service.release(canvasId, nodeId, token, "session-a");

        assertFalse(service.isLeased(canvasId, nodeId));
        assertTrue(leaseRepository.find(canvasId, nodeId).isEmpty());
    }

    @Test
    void releaseIsIdempotentForAMissingLease() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));

        service.release(canvasId, nodeId, "not-a-lease", "session-a");

        assertTrue(leaseRepository.find(canvasId, nodeId).isEmpty());
    }

    @Test
    void releaseRejectsAForeignToken() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        grantedToken("session-a");

        BizException exception = assertThrows(BizException.class,
                () -> service.release(canvasId, nodeId, "not-a-lease", "session-a"));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void releaseRejectsAnotherEditorEvenWithTheToken() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        BizException exception = assertThrows(BizException.class,
                () -> service.release(canvasId, nodeId, token, "session-b"));

        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, exception.errorCode());
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void expiredLeaseIsReclaimableByAnotherHolder() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String stale = grantedToken("session-a");
        clock.advance(TTL.plusSeconds(1));

        EditLeaseService.LeaseGrant granted = service.acquire(canvasId, nodeId, "session-b", TTL);

        assertNotEquals(stale, granted.token());
        assertTrue(service.isLeased(canvasId, nodeId));
        assertEquals(List.of("session-b"), leaseRepository.findByCanvas(canvasId).stream()
                .map(LeaseRecord::holder).toList());
    }

    @Test
    void concurrentAcquiresGrantTheLeaseOnlyOnce() throws Exception {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        CyclicBarrier start = new CyclicBarrier(2);
        List<Object> outcomes;
        try (ExecutorService executor = Executors.newFixedThreadPool(2)) {
            Callable<Object> attempt = () -> {
                start.await();
                try {
                    return service.acquire(canvasId, nodeId, Thread.currentThread().getName(), TTL);
                } catch (BizException exception) {
                    return exception;
                }
            };
            Future<Object> first = executor.submit(attempt);
            Future<Object> second = executor.submit(attempt);
            outcomes = List.of(first.get(), second.get());
        }

        assertEquals(1, outcomes.stream().filter(EditLeaseService.LeaseGrant.class::isInstance).count());
        BizException rejected = (BizException) outcomes.stream()
                .filter(BizException.class::isInstance)
                .findFirst()
                .orElseThrow();
        assertEquals(CanvasErrorCode.LEASE_HELD_BY_OTHER, rejected.errorCode());
        assertEquals(1, leaseRepository.findByCanvas(canvasId).size());
    }

    @Test
    void renewByAnotherHolderLeavesTheLeaseUntouched() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        assertThrows(BizException.class, () -> service.renew(canvasId, nodeId, token, "session-b", TTL));

        assertEquals("session-a", leaseRepository.find(canvasId, nodeId).orElseThrow().holder());
    }

    @Test
    void leasesAreScopedToTheirNode() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        grantedToken("session-a");

        assertFalse(service.isLeased(canvasId, Id.generate()));
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void persistsTheLeaseWithItsExpiry() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");

        LeaseRecord stored = leaseRepository.find(canvasId, nodeId).orElseThrow();
        assertEquals(canvasId, stored.canvasId());
        assertEquals(nodeId, stored.nodeId());
        assertEquals("session-a", stored.holder());
        assertEquals(token, stored.token());
        assertEquals(clock.instant().plus(TTL), stored.expiresAt());
        assertEquals(1, leaseRepository.findByCanvas(canvasId).size());
    }

    @Test
    void renewAndReleaseSurviveAServiceRestart() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));
        String token = grantedToken("session-a");
        EditLeaseService restarted = new EditLeaseService(leaseRepository, canvasRepository, clock);
        clock.advance(Duration.ofSeconds(20));

        restarted.renew(canvasId, nodeId, token, "session-a", TTL);
        restarted.release(canvasId, nodeId, token, "session-a");
        assertFalse(restarted.isLeased(canvasId, nodeId));
    }

    @Test
    void rejectsInvalidHolderAndTtl() {
        canvasRepository.store(new Canvas(canvasId, 0, List.of(), List.of()));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "", TTL)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, null, TTL)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-a", Duration.ZERO)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-a", TTL.negated())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-a", EditLeaseService.MAX_TTL.plusSeconds(1)))
                .errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(null, nodeId, "session-a", TTL)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.isLeased(canvasId, null)).errorCode());
    }

    private String grantedToken(String holder) {
        return service.acquire(canvasId, nodeId, holder, TTL).token();
    }

    private static final class InMemoryCanvasRepository implements CanvasRepository {

        private final Map<Id, Canvas> canvases = new HashMap<>();

        void store(Canvas canvas) {
            canvases.put(canvas.id(), canvas);
        }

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
    }

    private static final class InMemoryLeaseRepository implements CanvasEditLeaseRepository {

        private final Map<LeaseKey, LeaseRecord> leases = new HashMap<>();

        @Override
        public Optional<LeaseRecord> find(Id canvasId, Id nodeId) {
            return Optional.ofNullable(leases.get(new LeaseKey(canvasId, nodeId)));
        }

        @Override
        public Optional<LeaseRecord> findByToken(String token) {
            return leases.values().stream()
                    .filter(lease -> token.equals(lease.token()))
                    .findFirst();
        }

        @Override
        public List<LeaseRecord> findByCanvas(Id canvasId) {
            return leases.values().stream().filter(lease -> lease.canvasId().equals(canvasId)).toList();
        }

        @Override
        public void save(LeaseRecord lease) {
            leases.put(new LeaseKey(lease.canvasId(), lease.nodeId()), lease);
        }

        @Override
        public void delete(Id canvasId, Id nodeId) {
            leases.remove(new LeaseKey(canvasId, nodeId));
        }

        @Override
        public synchronized boolean tryGrant(LeaseRecord lease, Instant now) {
            LeaseRecord current = leases.get(new LeaseKey(lease.canvasId(), lease.nodeId()));
            if (current != null && current.activeAt(now) && !current.holder().equals(lease.holder())) {
                return false;
            }
            leases.put(new LeaseKey(lease.canvasId(), lease.nodeId()), lease);
            return true;
        }

        @Override
        public synchronized boolean tryRenew(LeaseRecord lease, Instant now) {
            LeaseRecord current = leases.get(new LeaseKey(lease.canvasId(), lease.nodeId()));
            if (current == null || !current.activeAt(now) || !current.holder().equals(lease.holder())
                    || !lease.token().equals(current.token())) {
                return false;
            }
            leases.put(new LeaseKey(lease.canvasId(), lease.nodeId()), lease);
            return true;
        }

        @Override
        public synchronized boolean tryRelease(Id canvasId, Id nodeId, String holder, String token) {
            LeaseRecord current = leases.get(new LeaseKey(canvasId, nodeId));
            if (current == null || !current.holder().equals(holder) || !current.token().equals(token)) {
                return false;
            }
            leases.remove(new LeaseKey(canvasId, nodeId));
            return true;
        }
    }

    private record LeaseKey(Id canvasId, Id nodeId) {
    }

    private static final class MutableClock extends Clock {

        private final AtomicReference<Instant> now;

        private MutableClock(Instant start) {
            this.now = new AtomicReference<>(start);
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
            return now.get();
        }

        private void advance(Duration duration) {
            now.updateAndGet(current -> current.plus(duration));
        }
    }
}
