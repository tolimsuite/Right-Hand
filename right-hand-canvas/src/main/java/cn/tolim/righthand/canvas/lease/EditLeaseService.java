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
import java.util.Optional;
import java.util.UUID;

public final class EditLeaseService {

    private final CanvasEditLeaseRepository leaseRepository;
    private final Clock clock;

    public EditLeaseService(CanvasEditLeaseRepository leaseRepository) {
        this(leaseRepository, Clock.systemUTC());
    }

    EditLeaseService(CanvasEditLeaseRepository leaseRepository, Clock clock) {
        this.leaseRepository = Validate.notNull(leaseRepository, "leaseRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public LeaseToken acquire(Id canvasId, Id nodeId, String holder, Duration ttl) {
        Id canvas = Validate.notNull(canvasId, "canvasId");
        Id node = Validate.notNull(nodeId, "nodeId");
        String owner = Validate.lengthBetween(holder, "holder", 1, LeaseRecord.MAX_HOLDER_LENGTH);
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        Optional<LeaseRecord> current = leaseRepository.find(canvas, node);
        if (current.isPresent() && current.get().activeAt(now)) {
            if (!current.get().holder().equals(owner)) {
                return new LeaseToken.Conflict(current.get().holder());
            }
            String token = current.get().token() != null ? current.get().token() : newToken();
            leaseRepository.save(new LeaseRecord(canvas, node, owner, token, now.plus(extension)));
            return new LeaseToken.Granted(token);
        }
        String token = newToken();
        leaseRepository.save(new LeaseRecord(canvas, node, owner, token, now.plus(extension)));
        return new LeaseToken.Granted(token);
    }

    public boolean renew(String token, Duration ttl) {
        String value = Validate.notBlank(token, "token");
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        Optional<LeaseRecord> current = leaseRepository.findByToken(value)
                .filter(lease -> lease.activeAt(now));
        if (current.isEmpty()) {
            return false;
        }
        LeaseRecord lease = current.get();
        leaseRepository.save(new LeaseRecord(lease.canvasId(), lease.nodeId(), lease.holder(), value,
                now.plus(extension)));
        return true;
    }

    public boolean release(String token) {
        String value = Validate.notBlank(token, "token");
        Optional<LeaseRecord> current = leaseRepository.findByToken(value);
        if (current.isEmpty() || !current.get().activeAt(clock.instant())) {
            return false;
        }
        leaseRepository.delete(current.get().canvasId(), current.get().nodeId());
        return true;
    }

    public boolean isLeased(Id canvasId, Id nodeId) {
        Id canvas = Validate.notNull(canvasId, "canvasId");
        Id node = Validate.notNull(nodeId, "nodeId");
        return leaseRepository.find(canvas, node)
                .filter(lease -> lease.activeAt(clock.instant()))
                .isPresent();
    }

    private static String newToken() {
        return UUID.randomUUID().toString();
    }

    private static Duration ttl(Duration ttl) {
        Validate.notNull(ttl, "ttl");
        Validate.isTrue(!ttl.isZero() && !ttl.isNegative(), CommunalErrorCode.INVALID_ARGUMENT, "ttl");
        return ttl;
    }
}
