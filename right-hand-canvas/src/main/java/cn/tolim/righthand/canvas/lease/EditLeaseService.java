// Ported from open-ai-canvas (MIT), backend/internal/canvas/edit_leases.go
package cn.tolim.righthand.canvas.lease;

import cn.tolim.righthand.canvas.error.CanvasErrorCode;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.canvas.CanvasEditLeaseRepository;
import cn.tolim.righthand.domain.canvas.CanvasRepository;
import cn.tolim.righthand.domain.canvas.LeaseRecord;

import java.time.Clock;
import java.time.Duration;
import java.time.Instant;
import java.util.Optional;
import java.util.UUID;

public final class EditLeaseService {

    public static final Duration DEFAULT_TTL = Duration.ofSeconds(30);
    public static final Duration MAX_TTL = Duration.ofHours(1);

    private final CanvasEditLeaseRepository leaseRepository;
    private final CanvasRepository canvasRepository;
    private final Clock clock;

    public EditLeaseService(CanvasEditLeaseRepository leaseRepository, CanvasRepository canvasRepository) {
        this(leaseRepository, canvasRepository, Clock.systemUTC());
    }

    public EditLeaseService(CanvasEditLeaseRepository leaseRepository, CanvasRepository canvasRepository, Clock clock) {
        this.leaseRepository = Validate.notNull(leaseRepository, "leaseRepository");
        this.canvasRepository = Validate.notNull(canvasRepository, "canvasRepository");
        this.clock = Validate.notNull(clock, "clock");
    }

    public LeaseGrant acquire(Id canvasId, Id nodeId, String holder, Duration ttl) {
        Id canvas = requireCanvas(canvasId);
        Id node = Validate.notNull(nodeId, "nodeId");
        String owner = holder(holder);
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        String token = leaseRepository.find(canvas, node)
                .filter(lease -> lease.activeAt(now) && lease.holder().equals(owner))
                .map(lease -> lease.token() != null ? lease.token() : newToken())
                .orElseGet(EditLeaseService::newToken);
        Instant expiresAt = now.plus(extension);
        // The conditional write is the only decision point; the read above just keeps a holder's token stable.
        if (!leaseRepository.tryGrant(new LeaseRecord(canvas, node, owner, token, expiresAt), now)) {
            String currentHolder = leaseRepository.find(canvas, node)
                    .filter(lease -> lease.activeAt(now))
                    .map(LeaseRecord::holder)
                    .orElse(owner);
            throw new BizException(CanvasErrorCode.LEASE_HELD_BY_OTHER, node.value(), currentHolder);
        }
        return new LeaseGrant(node, token, expiresAt);
    }

    public LeaseGrant renew(Id canvasId, Id nodeId, String token, String holder, Duration ttl) {
        Id canvas = requireCanvas(canvasId);
        Id node = Validate.notNull(nodeId, "nodeId");
        String value = Validate.notBlank(token, "token");
        String owner = holder(holder);
        Duration extension = ttl(ttl);
        Instant now = clock.instant();
        LeaseRecord lease = leaseRepository.find(canvas, node)
                .orElseThrow(() -> new BizException(CanvasErrorCode.LEASE_NOT_FOUND, node.value()));
        Validate.isTrue(lease.activeAt(now), CanvasErrorCode.LEASE_EXPIRED, node.value());
        requireHolder(lease, value, owner);
        Instant expiresAt = now.plus(extension);
        if (!leaseRepository.tryRenew(new LeaseRecord(canvas, node, owner, value, expiresAt), now)) {
            // The read above classified the failure; the conditional write lost to a concurrent change.
            throw new BizException(CommunalErrorCode.CONFLICT, node.value());
        }
        return new LeaseGrant(node, value, expiresAt);
    }

    public void release(Id canvasId, Id nodeId, String token, String holder) {
        Id canvas = requireCanvas(canvasId);
        Id node = Validate.notNull(nodeId, "nodeId");
        String value = Validate.notBlank(token, "token");
        String owner = holder(holder);
        Optional<LeaseRecord> current = leaseRepository.find(canvas, node);
        if (current.isEmpty()) {
            return;
        }
        requireHolder(current.get(), value, owner);
        if (!leaseRepository.tryRelease(canvas, node, owner, value)) {
            throw new BizException(CommunalErrorCode.CONFLICT, node.value());
        }
    }

    public boolean isLeased(Id canvasId, Id nodeId) {
        Id canvas = Validate.notNull(canvasId, "canvasId");
        Id node = Validate.notNull(nodeId, "nodeId");
        return leaseRepository.find(canvas, node)
                .filter(lease -> lease.activeAt(clock.instant()))
                .isPresent();
    }

    private Id requireCanvas(Id canvasId) {
        Id canvas = Validate.notNull(canvasId, "canvasId");
        if (!canvasRepository.exists(canvas)) {
            throw new BizException(CanvasErrorCode.CANVAS_NOT_FOUND, canvas.value());
        }
        return canvas;
    }

    private static void requireHolder(LeaseRecord lease, String token, String holder) {
        if (!lease.holder().equals(holder) || !token.equals(lease.token())) {
            throw new BizException(CanvasErrorCode.LEASE_HELD_BY_OTHER, lease.nodeId().value(), lease.holder());
        }
    }

    private static String holder(String holder) {
        return Validate.lengthBetween(holder, "holder", 1, LeaseRecord.MAX_HOLDER_LENGTH);
    }

    private static String newToken() {
        return UUID.randomUUID().toString();
    }

    private static Duration ttl(Duration ttl) {
        Validate.notNull(ttl, "ttl");
        Validate.isTrue(!ttl.isZero() && !ttl.isNegative() && ttl.compareTo(MAX_TTL) <= 0,
                CommunalErrorCode.INVALID_ARGUMENT, "ttl");
        return ttl;
    }

    public record LeaseGrant(Id nodeId, String token, Instant expiresAt) {

        public LeaseGrant {
            Validate.notNull(nodeId, "nodeId");
            Validate.notBlank(token, "token");
            Validate.notNull(expiresAt, "expiresAt");
        }
    }
}
