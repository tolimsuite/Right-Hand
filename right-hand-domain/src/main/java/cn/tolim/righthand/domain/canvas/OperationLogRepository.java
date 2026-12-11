package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;

import java.util.Optional;

public interface OperationLogRepository {

    Optional<OperationReceipt> findReceipt(Id canvasId, MutationId idempotencyKey);

    void markApplied(OperationReceipt receipt);
}
