package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;

public interface OperationLogRepository {

    boolean isApplied(Id canvasId, MutationId idempotencyKey);

    void markApplied(Id canvasId, MutationId idempotencyKey, Id operationId);
}
