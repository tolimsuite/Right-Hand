// Ported from open-ai-canvas (MIT), backend/internal/canvas/edit_leases.go
package cn.tolim.righthand.canvas.lease;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class EditLeaseService {

    private final CanvasEditLeaseRepository leaseRepository;
    private final Clock clock;
    private final Map<LeaseKey, String> tokenByKey = new HashMap<>();
    private final Map<String, LeaseKey> keyByToken = new HashMap<>();

    public EditLeaseService(CanvasEditLeaseRepository leaseRepository) {
        this(leaseRepository, Clock.systemUTC());
    }

    EditLeaseService(CanvasEditLeaseRepository leaseRepository, Clock clock) {
        this.leaseRepository = Validate.notNull(leaseRepository, "leaseRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public synchronized LeaseToken acquire(Id canvasId, Id nodeId, String holder, Duration ttl) {
        LeaseKey key = key(canvasId, nodeId);
        String owner = Validate.lengthBetween(holder, "holder", 1, LeaseRecord.MAX_HOLDER_LENGTH);
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        Optional<LeaseRecord> current = leaseRepository.find(key.canvasId(), key.nodeId());
        if (current.isPresent() && current.get().activeAt(now)) {
            if (!current.get().holder().equals(owner)) {
                return new LeaseToken.Conflict(current.get().holder());
            }
            String existing = tokenByKey.get(key);
            String token = existing != null ? existing : issueToken(key);
            leaseRepository.save(new LeaseRecord(key.canvasId(), key.nodeId(), owner, now.plus(extension)));
            return new LeaseToken.Granted(token);
        }
        String token = issueToken(key);
        leaseRepository.save(new LeaseRecord(key.canvasId(), key.nodeId(), owner, now.plus(extension)));
        return new LeaseToken.Granted(token);
    }

    public synchronized boolean renew(String token, Duration ttl) {
        String value = Validate.notBlank(token, "token");
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        LeaseKey key = keyByToken.get(value);
        if (key == null) {
            return false;
        }
        Optional<LeaseRecord> current = leaseRepository.find(key.canvasId(), key.nodeId());
        if (current.isEmpty() || !current.get().activeAt(now)) {
            forget(value);
            return false;
        }
        leaseRepository.save(new LeaseRecord(key.canvasId(), key.nodeId(), current.get().holder(),
                now.plus(extension)));
        return true;
    }

    public synchronized boolean release(String token) {
        String value = Validate.notBlank(token, "token");
        LeaseKey key = keyByToken.get(value);
        if (key == null) {
            return false;
        }
        Optional<LeaseRecord> current = leaseRepository.find(key.canvasId(), key.nodeId());
        forget(value);
        if (current.isEmpty() || !current.get().activeAt(clock.instant())) {
            return false;
        }
        leaseRepository.delete(key.canvasId(), key.nodeId());
        return true;
    }

    public synchronized boolean isLeased(Id canvasId, Id nodeId) {
        LeaseKey key = key(canvasId, nodeId);
        return leaseRepository.find(key.canvasId(), key.nodeId())
                .filter(lease -> lease.activeAt(clock.instant()))
                .isPresent();
    }

    private String issueToken(LeaseKey key) {
        tokenByKey.remove(key);
        keyByToken.values().removeIf(existing -> existing.equals(key));
        String token = UUID.randomUUID().toString();
        tokenByKey.put(key, token);
        keyByToken.put(token, key);
        return token;
    }

    private void forget(String token) {
        LeaseKey key = keyByToken.remove(token);
        if (key != null) {
            tokenByKey.remove(key, token);
        }
    }

    private static Duration ttl(Duration ttl) {
        Validate.notNull(ttl, "ttl");
        Validate.isTrue(!ttl.isZero() && !ttl.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "ttl");
        return ttl;
    }

    private static LeaseKey key(Id canvasId, Id nodeId) {
        return new LeaseKey(Validate.notNull(canvasId, "canvasId"), Validate.notNull(nodeId, "nodeId"));
    }

    private record LeaseKey(Id canvasId, Id nodeId) {
    }
}
