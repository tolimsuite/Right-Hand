package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;

import java.time.Instant;
import java.util.List;
import java.util.Optional;

public interface CanvasEditLeaseRepository {

    Optional<LeaseRecord> find(Id canvasId, Id nodeId);

    Optional<LeaseRecord> findByToken(String token);

    List<LeaseRecord> findByCanvas(Id canvasId);

    void save(LeaseRecord lease);

    void delete(Id canvasId, Id nodeId);

    // Conditionally writes the lease: an active lease of another holder rejects the write.
    default boolean tryGrant(LeaseRecord lease, Instant now) {
        Optional<LeaseRecord> current = find(lease.canvasId(), lease.nodeId());
        if (current.isPresent() && current.get().activeAt(now) && !current.get().holder().equals(lease.holder())) {
            return false;
        }
        save(lease);
        return true;
    }

    // Conditionally extends the lease: only the still-active lease owned by holder and token is renewed.
    default boolean tryRenew(LeaseRecord lease, Instant now) {
        Optional<LeaseRecord> current = find(lease.canvasId(), lease.nodeId());
        if (current.isEmpty() || !current.get().activeAt(now) || !current.get().holder().equals(lease.holder())
                || !lease.token().equals(current.get().token())) {
            return false;
        }
        save(lease);
        return true;
    }

    // Conditionally deletes the lease: only the lease owned by holder and token is released.
    default boolean tryRelease(Id canvasId, Id nodeId, String holder, String token) {
        Optional<LeaseRecord> current = find(canvasId, nodeId);
        if (current.isEmpty() || !current.get().holder().equals(holder) || !token.equals(current.get().token())) {
            return false;
        }
        delete(canvasId, nodeId);
        return true;
    }
}
