package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;

import java.time.Instant;
import java.util.Map;
import java.util.regex.Pattern;

public record OperationReceipt(Id canvasId, MutationId idempotencyKey, Id operationId, String digest,
                               Map<String, Object> result, long baseRevision, Instant appliedAt) {

    private static final Pattern SHA_256_HEX = Pattern.compile("^[a-f0-9]{64}$");

    public OperationReceipt {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(idempotencyKey, "idempotencyKey");
        Validate.notNull(operationId, "operationId");
        Validate.matches(digest, "digest", SHA_256_HEX);
        result = Map.copyOf(Validate.notNull(result, "result"));
        Validate.range(baseRevision, "baseRevision", 0, Long.MAX_VALUE);
        Validate.notNull(appliedAt, "appliedAt");
    }
}
