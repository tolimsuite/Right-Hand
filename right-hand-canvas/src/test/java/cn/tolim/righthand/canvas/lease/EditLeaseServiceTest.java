package cn.tolim.righthand.canvas.lease;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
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
import java.util.concurrent.atomic.AtomicReference;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertInstanceOf;
import static org.junit.jupiter.api.Assertions.assertNotEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

class EditLeaseServiceTest {

    private static final Duration TTL = Duration.ofSeconds(30);

    private final MutableClock clock = new MutableClock(Instant.parse("2026-01-02T03:04:05Z"));
    private final InMemoryLeaseRepository leaseRepository = new InMemoryLeaseRepository();
    private final EditLeaseService service = new EditLeaseService(leaseRepository, clock);
    private final Id canvasId = Id.generate();
    private final Id nodeId = Id.generate();

    @Test
    void acquireGrantsTokenForFreeNode() {
        LeaseToken.Granted granted = assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, "session-a", TTL));

        assertTrue(granted.token().length() >= 8);
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void acquireReportsConflictWithTheCurrentHolder() {
        LeaseToken.Granted held = assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, "session-a", TTL));

        LeaseToken.Conflict conflict = assertInstanceOf(LeaseToken.Conflict.class,
                service.acquire(canvasId, nodeId, "session-b", TTL));

        assertEquals("session-a", conflict.holder());
        assertEquals(held.token(), assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, "session-a", TTL)).token());
    }

    @Test
    void acquireByTheSameHolderKeepsItsToken() {
        LeaseToken.Granted first = assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, "session-a", TTL));

        LeaseToken.Granted second = assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, "session-a", TTL));

        assertEquals(first.token(), second.token());
    }

    @Test
    void renewExtendsAnActiveLease() {
        String token = grantedToken("session-a");

        clock.advance(Duration.ofSeconds(20));
        assertTrue(service.renew(token, TTL));

        clock.advance(Duration.ofSeconds(20));
        assertTrue(service.isLeased(canvasId, nodeId));
        clock.advance(Duration.ofSeconds(15));
        assertFalse(service.isLeased(canvasId, nodeId));
    }

    @Test
    void renewRejectsUnknownToken() {
        grantedToken("session-a");

        assertFalse(service.renew("not-a-lease", TTL));
    }

    @Test
    void renewRejectsAnExpiredLease() {
        String token = grantedToken("session-a");

        clock.advance(TTL);

        assertFalse(service.renew(token, TTL));
        assertFalse(service.isLeased(canvasId, nodeId));
    }

    @Test
    void releaseRemovesTheLease() {
        String token = grantedToken("session-a");

        assertTrue(service.release(token));
        assertFalse(service.isLeased(canvasId, nodeId));
        assertFalse(service.release(token));
    }

    @Test
    void releaseRejectsAForeignToken() {
        grantedToken("session-a");

        assertFalse(service.release("not-a-lease"));
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void expiredLeaseIsReclaimableByAnotherHolder() {
        String stale = grantedToken("session-a");
        clock.advance(TTL.plusSeconds(1));

        LeaseToken.Granted granted = assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, "session-b", TTL));

        assertNotEquals(stale, granted.token());
        assertFalse(service.renew(stale, TTL));
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void leasesAreScopedToTheirNode() {
        grantedToken("session-a");

        assertFalse(service.isLeased(canvasId, Id.generate()));
        assertTrue(service.isLeased(canvasId, nodeId));
    }

    @Test
    void persistsTheLeaseWithItsExpiry() {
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
        String token = grantedToken("session-a");
        EditLeaseService restarted = new EditLeaseService(leaseRepository, clock);
        clock.advance(Duration.ofSeconds(20));

        assertTrue(restarted.renew(token, TTL));
        assertTrue(restarted.release(token));
        assertFalse(restarted.isLeased(canvasId, nodeId));
    }

    @Test
    void releaseDeletesThePersistedLease() {
        String token = grantedToken("session-a");

        assertTrue(service.release(token));
        assertTrue(leaseRepository.find(canvasId, nodeId).isEmpty());
    }

    @Test
    void rejectsInvalidHolderAndTtl() {
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "", TTL)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, null, TTL)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-a", Duration.ZERO)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(canvasId, nodeId, "session-a", TTL.negated())).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.acquire(null, nodeId, "session-a", TTL)).errorCode());
        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, assertThrows(BizException.class,
                () -> service.isLeased(canvasId, null)).errorCode());
    }

    private String grantedToken(String holder) {
        return assertInstanceOf(LeaseToken.Granted.class,
                service.acquire(canvasId, nodeId, holder, TTL)).token();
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
