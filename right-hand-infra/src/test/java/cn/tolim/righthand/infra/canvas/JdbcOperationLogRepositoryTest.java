package cn.tolim.righthand.infra.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcOperationLogRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcOperationLogRepository repository = new JdbcOperationLogRepository(jdbc);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void isAppliedReadsExistenceFlag() {
        @SuppressWarnings("unchecked")
        JdbcClient.MappedQuerySpec<Boolean> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(Boolean.class);
        when(query.single()).thenReturn(true);
        MutationId key = MutationId.of("task-1-op-1");
        assertTrue(repository.isApplied(Id.generate(), key));
        verify(spec).param("idempotencyKey", key.value());
    }

    @Test
    void markAppliedWritesReceipt() {
        when(spec.update()).thenReturn(1);
        MutationId key = MutationId.of("task-1-op-1");
        repository.markApplied(Id.generate(), key, Id.generate());
        verify(spec).update();
        verify(spec).param("idempotencyKey", key.value());
    }
}
