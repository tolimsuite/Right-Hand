// Ported from open-ai-canvas (MIT), backend/internal/canvas/edit_leases.go
package cn.tolim.righthand.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.HashMap;
import java.util.Map;
import java.util.UUID;

public final class EditLeaseService {

    private static final int MAX_HOLDER_LENGTH = 160;

    private final Map<LeaseKey, Lease> leases = new HashMap<>();
    private final Clock clock;

    public EditLeaseService() {
        this(Clock.systemUTC());
    }

    EditLeaseService(Clock clock) {
        this.clock = Validate.notNull(clock, "clock");
    }

    public synchronized LeaseToken acquire(Id canvasId, Id nodeId, String holder, Duration ttl) {
        LeaseKey key = key(canvasId, nodeId);
        String owner = Validate.lengthBetween(holder, "holder", 1, MAX_HOLDER_LENGTH);
        Instant now = clock.instant();
        Lease current = leases.get(key);
        if (current != null && current.activeAt(now)) {
            if (!current.holder().equals(owner)) {
                return new LeaseToken.Conflict(current.holder());
            }
            leases.put(key, new Lease(current.holder(), current.token(), now.plus(ttl(ttl))));
            return new LeaseToken.Granted(current.token());
        }
        Lease granted = new Lease(owner, UUID.randomUUID().toString(), now.plus(ttl(ttl)));
        leases.put(key, granted);
        return new LeaseToken.Granted(granted.token());
    }

    public synchronized boolean renew(String token, Duration ttl) {
        String value = Validate.notBlank(token, "token");
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        for (Map.Entry<LeaseKey, Lease> entry : leases.entrySet()) {
            Lease lease = entry.getValue();
            if (lease.token().equals(value) && lease.activeAt(now)) {
                entry.setValue(new Lease(lease.holder(), lease.token(), now.plus(extension)));
                return true;
            }
        }
        return false;
    }

    public synchronized boolean release(String token) {
        String value = Validate.notBlank(token, "token");
        Instant now = clock.instant();
        for (Map.Entry<LeaseKey, Lease> entry : leases.entrySet()) {
            Lease lease = entry.getValue();
            if (lease.token().equals(value) && lease.activeAt(now)) {
                leases.remove(entry.getKey());
                return true;
            }
        }
        return false;
    }

    public synchronized boolean isLeased(Id canvasId, Id nodeId) {
        Lease lease = leases.get(key(canvasId, nodeId));
        return lease != null && lease.activeAt(clock.instant());
    }

    private static Duration ttl(Duration ttl) {
        Validate.notNull(ttl, "ttl");
        Validate.isTrue(!ttl.isZero() && !ttl.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "ttl");
        return ttl;
    }

    private static LeaseKey key(Id canvasId, Id nodeId) {
        return new LeaseKey(Validate.notNull(canvasId, "canvasId"), Validate.notNull(nodeId, "nodeId"));
    }

    private record Lease(String holder, String token, Instant expiresAt) {

        boolean activeAt(Instant now) {
            return expiresAt.isAfter(now);
        }
    }

    private record LeaseKey(Id canvasId, Id nodeId) {
    }
}
