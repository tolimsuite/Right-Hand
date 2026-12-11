package cn.tolim.righthand.infra.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskFailure;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Map;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcTaskRepositoryTest {

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final ObjectMapper mapper = new ObjectMapper();
    private final JdbcTaskRepository repository = new JdbcTaskRepository(jdbc, mapper);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void mapTaskReadsFailedTask() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        Instant createdAt = Instant.parse("2026-12-11T00:00:00Z");
        when(resultSet.getString("task_id")).thenReturn(taskId.value());
        when(resultSet.getString("canvas_id")).thenReturn(canvasId.value());
        when(resultSet.getLong("canvas_version")).thenReturn(3L);
        when(resultSet.getString("prompt")).thenReturn("draw a cat");
        when(resultSet.getString("options")).thenReturn("{}");
        when(resultSet.getString("status")).thenReturn("FAILED");
        when(resultSet.getString("failure_code")).thenReturn("AGENT_FAILED");
        when(resultSet.getString("failure_message")).thenReturn("boom");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(createdAt.atOffset(ZoneOffset.UTC));

        Task task = JdbcTaskRepository.mapTask(resultSet, mapper);
        assertEquals(taskId, task.taskId());
        assertEquals(canvasId, task.canvasId());
        assertEquals(3, task.canvasVersion());
        assertEquals(TaskStatus.FAILED, task.status());
        assertEquals(new TaskFailure("AGENT_FAILED", "boom"), task.failure());
        assertEquals(Map.of(), task.options());
        assertEquals(createdAt, task.createdAt());
    }

    @Test
    void mapTaskRejectsMalformedOptions() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("task_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("canvas_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("prompt")).thenReturn("prompt");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(Instant.parse("2026-12-11T00:00:00Z").atOffset(ZoneOffset.UTC));
        when(resultSet.getString("status")).thenReturn("PENDING");
        when(resultSet.getString("options")).thenReturn("{bad");
        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> JdbcTaskRepository.mapTask(resultSet, mapper)).errorCode());
    }

    @Test
    void saveWritesTaskRow() {
        when(spec.update()).thenReturn(1);
        Task task = new Task(Id.generate(), Id.generate(), 1, "prompt", Map.of(),
                TaskStatus.PENDING, null, Instant.parse("2026-12-11T00:00:00Z"));
        repository.save(task);
        verify(spec).update();
        verify(spec).param("status", "PENDING");
        verify(spec).param("options", "{}");
    }
}
