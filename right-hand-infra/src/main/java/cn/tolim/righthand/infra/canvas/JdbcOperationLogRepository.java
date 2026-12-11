package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.OperationLogRepository;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

public final class JdbcOperationLogRepository implements OperationLogRepository {

    private static final ObjectMapper MAPPER = new ObjectMapper();
    private static final TypeReference<Map<String, Object>> RESULT = new TypeReference<>() {
    };

    private final JdbcClient jdbc;

    public JdbcOperationLogRepository(JdbcClient jdbc) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
    }

    @Override
    public Optional<OperationReceipt> findReceipt(Id canvasId, MutationId idempotencyKey) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(idempotencyKey, "idempotencyKey");
        return jdbc.sql("""
                        select canvas_id, idempotency_key, operation_id, digest, result, base_revision, applied_at
                        from mutation_receipts
                        where canvas_id = :canvasId and idempotency_key = :idempotencyKey
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("idempotencyKey", idempotencyKey.value())
                .query((resultSet, rowNumber) -> mapReceipt(resultSet))
                .optional();
    }

    @Override
    public void markApplied(OperationReceipt receipt) {
        Validate.notNull(receipt, "receipt");
        jdbc.sql("""
                        insert into mutation_receipts (canvas_id, idempotency_key, operation_id, digest, result,
                                                       base_revision, applied_at)
                        values (:canvasId, :idempotencyKey, :operationId, :digest, cast(:result as jsonb),
                                :baseRevision, now())
                        on conflict (canvas_id, idempotency_key) do nothing
                        """)
                .param("canvasId", UUID.fromString(receipt.canvasId().value()))
                .param("idempotencyKey", receipt.idempotencyKey().value())
                .param("operationId", UUID.fromString(receipt.operationId().value()))
                .param("digest", receipt.digest())
                .param("result", resultJson(receipt.result()))
                .param("baseRevision", receipt.baseRevision())
                .update();
    }

    static OperationReceipt mapReceipt(ResultSet resultSet) throws SQLException {
        return new OperationReceipt(
                Id.of(resultSet.getString("canvas_id")),
                new MutationId(resultSet.getString("idempotency_key")),
                Id.of(resultSet.getString("operation_id")),
                resultSet.getString("digest"),
                resultFromJson(resultSet.getString("result")),
                resultSet.getLong("base_revision"),
                resultSet.getObject("applied_at", OffsetDateTime.class).toInstant());
    }

    private static String resultJson(Map<String, Object> result) {
        try {
            return MAPPER.writeValueAsString(result);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static Map<String, Object> resultFromJson(String json) {
        if (json == null) {
            return Map.of();
        }
        try {
            return MAPPER.readValue(json, RESULT);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
