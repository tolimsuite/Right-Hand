package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record LeaseRecord(Id canvasId, Id nodeId, String holder, String token, Instant expiresAt) {

    public static final int MAX_HOLDER_LENGTH = 160;
    public static final int MAX_TOKEN_LENGTH = 128;

    public LeaseRecord {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(nodeId, "nodeId");
        Validate.lengthBetween(holder, "holder", 1, MAX_HOLDER_LENGTH);
        // Leases persisted before the token column existed carry no token and expire within one ttl.
        if (token != null) {
            Validate.lengthBetween(token, "token", 1, MAX_TOKEN_LENGTH);
        }
        Validate.notNull(expiresAt, "expiresAt");
    }

    public boolean activeAt(Instant now) {
        return expiresAt.isAfter(Validate.notNull(now, "now"));
    }
}
