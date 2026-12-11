package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.time.Instant;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcOperationLogRepositoryTest {

    private static final Instant APPLIED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final String DIGEST = "a".repeat(64);

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcOperationLogRepository repository = new JdbcOperationLogRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findReceiptQueriesByCanvasAndIdempotencyKey() {
        Id canvasId = Id.generate();
        MutationId key = MutationId.of("task-1-op-1");
        JdbcClient.MappedQuerySpec<OperationReceipt> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.empty());

        assertEquals(Optional.empty(), repository.findReceipt(canvasId, key));

        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("idempotencyKey", key.value());
    }

    @Test
    void markAppliedWritesEveryReceiptColumn() {
        when(spec.update()).thenReturn(1);
        Id canvasId = Id.generate();
        MutationId key = MutationId.of("task-1-op-1");
        Id operationId = Id.generate();
        OperationReceipt receipt = new OperationReceipt(canvasId, key, operationId, DIGEST,
                Map.of("elementId", "node-1"), 3, APPLIED_AT);

        repository.markApplied(receipt);

        verify(spec).update();
        verify(spec).param("idempotencyKey", key.value());
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
        verify(spec).param("operationId", UUID.fromString(operationId.value()));
        verify(spec).param("digest", DIGEST);
        verify(spec).param("baseRevision", 3L);
    }
}
