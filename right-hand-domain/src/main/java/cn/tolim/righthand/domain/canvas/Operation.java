package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;

import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public record Operation(Id operationId, Id taskId, String type, OperationTarget target,
                        Map<String, Object> params, OperationPreconditions preconditions,
                        MutationId idempotencyKey, long canvasVersion) {

    public static final Pattern TYPE_PATTERN = Pattern.compile("^[a-z][a-z0-9]*(\\.[a-z][a-z0-9]*)+$");

    public Operation {
        Validate.notNull(operationId, "operationId");
        Validate.notNull(taskId, "taskId");
        Validate.matches(type, "type", TYPE_PATTERN);
        Validate.notNull(target, "target");
        params = params == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(params));
        Validate.notNull(idempotencyKey, "idempotencyKey");
        Validate.range(canvasVersion, "canvasVersion", 0, Long.MAX_VALUE);
    }
}
