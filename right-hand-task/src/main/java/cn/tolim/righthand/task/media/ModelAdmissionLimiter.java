package cn.tolim.righthand.task.media;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.ArrayList;
import java.util.HashMap;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.concurrent.atomic.AtomicLong;

// Ported from novanova (MIT): per-model admission control keeps one provider from absorbing every worker.
public final class ModelAdmissionLimiter {

    private final int maxConcurrentPerKey;
    private final Clock clock;
    private final Map<String, List<Lease>> active = new HashMap<>();
    private final AtomicLong sequence = new AtomicLong();

    public ModelAdmissionLimiter(int maxConcurrentPerKey, Clock clock) {
        this.maxConcurrentPerKey = Validate.range(maxConcurrentPerKey, "maxConcurrentPerKey", 1, Integer.MAX_VALUE);
        this.clock = Validate.notNull(clock, "clock");
    }

    public Optional<Lease> acquire(String modelKey, Duration ttl) {
        Validate.notBlank(modelKey, "modelKey");
        Validate.notNull(ttl, "ttl");
        Validate.isTrue(ttl.toMillis() >= 1, CommunalErrorCode.INVALID_ARGUMENT, "ttl");
        synchronized (active) {
            List<Lease> leases = active.computeIfAbsent(modelKey, key -> new ArrayList<>());
            // An expired lease belongs to a worker that died mid-call, so the slot is reclaimable.
            leases.removeIf(lease -> lease.isExpired(clock.instant()));
            if (leases.size() >= maxConcurrentPerKey) {
                return Optional.empty();
            }
            Lease lease = new Lease(modelKey, sequence.incrementAndGet(), clock.instant().plus(ttl));
            leases.add(lease);
            return Optional.of(lease);
        }
    }

    public void release(Lease lease) {
        if (lease == null) {
            return;
        }
        synchronized (active) {
            List<Lease> leases = active.get(lease.modelKey());
            if (leases == null) {
                return;
            }
            leases.removeIf(held -> held.leaseId() == lease.leaseId());
            if (leases.isEmpty()) {
                active.remove(lease.modelKey());
            }
        }
    }

    public record Lease(String modelKey, long leaseId, Instant expiresAt) {

        public Lease {
            Validate.notBlank(modelKey, "modelKey");
            Validate.notNull(expiresAt, "expiresAt");
        }

        boolean isExpired(Instant now) {
            return !expiresAt.isAfter(now);
        }
    }
}
