package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.util.UUID;

public final class JdbcOperationLogRepository implements OperationLogRepository {

    private final JdbcClient jdbc;

    public JdbcOperationLogRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public boolean isApplied(Id canvasId, MutationId idempotencyKey) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(idempotencyKey, "idempotencyKey");
        return jdbc.sql("""
                        select exists(select 1 from mutation_receipts
                                      where canvas_id = :canvasId and idempotency_key = :idempotencyKey)
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("idempotencyKey", idempotencyKey.value())
                .query(Boolean.class)
                .single();
    }

    @Override
    public void markApplied(Id canvasId, MutationId idempotencyKey, Id operationId) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(idempotencyKey, "idempotencyKey");
        Validate.notNull(operationId, "operationId");
        jdbc.sql("""
                        insert into mutation_receipts (canvas_id, idempotency_key, operation_id, applied_at)
                        values (:canvasId, :idempotencyKey, :operationId, now())
                        on conflict (canvas_id, idempotency_key) do nothing
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("idempotencyKey", idempotencyKey.value())
                .param("operationId", UUID.fromString(operationId.value()))
                .update();
    }
}
