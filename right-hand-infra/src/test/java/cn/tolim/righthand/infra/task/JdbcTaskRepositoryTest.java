package cn.tolim.righthand.infra.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.io.IOException;
import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.when;

class JdbcTaskRepositoryTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant CHECKPOINT_AT = Instant.parse("2026-12-11T01:00:00Z");
    private static final String SHA = "a".repeat(64);
    private static final String CHECKPOINT_JSON = "{\"providerTaskIds\":[\"provider-1\"],"
            + "\"artifacts\":[{\"uri\":\"file:///a.png\",\"sha256\":\"" + SHA + "\",\"sizeBytes\":10}],"
            + "\"resumeToken\":\"resume-1\",\"updatedAt\":\"2026-12-11T01:00:00Z\"}";

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final ObjectMapper mapper = mapperWithInstants();
    private final JdbcTaskRepository repository = new JdbcTaskRepository(jdbc, mapper);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void mapTaskReadsFailedTaskWithCheckpointAndAttempts() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        Id taskId = Id.generate();
        Id canvasId = Id.generate();
        when(resultSet.getString("task_id")).thenReturn(taskId.value());
        when(resultSet.getString("canvas_id")).thenReturn(canvasId.value());
        when(resultSet.getLong("canvas_version")).thenReturn(3L);
        when(resultSet.getString("prompt")).thenReturn("draw a cat");
        when(resultSet.getString("provider_id")).thenReturn("openai");
        when(resultSet.getString("model_id")).thenReturn("gpt-image-1");
        when(resultSet.getString("options")).thenReturn("{}");
        when(resultSet.getString("status")).thenReturn("FAILED");
        when(resultSet.getString("failure_code")).thenReturn("AGENT_FAILED");
        when(resultSet.getString("failure_message")).thenReturn("boom");
        when(resultSet.getString("checkpoint")).thenReturn(CHECKPOINT_JSON);
        when(resultSet.getInt("attempt_count")).thenReturn(4);
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        Task task = JdbcTaskRepository.mapTask(resultSet, mapper);
        assertEquals(taskId, task.taskId());
        assertEquals(canvasId, task.canvasId());
        assertEquals(3, task.canvasVersion());
        assertEquals("openai", task.providerId());
        assertEquals("gpt-image-1", task.modelId());
        assertEquals(TaskStatus.FAILED, task.status());
        assertEquals(new TaskFailure("AGENT_FAILED", "boom"), task.failure());
        assertEquals(Map.of(), task.options());
        assertEquals(checkpoint(), task.checkpoint());
        assertEquals(4, task.attemptCount());
        assertEquals(CREATED_AT, task.createdAt());
    }

    @Test
    void mapTaskReadsPendingTaskWithoutCheckpoint() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("task_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("canvas_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("prompt")).thenReturn("prompt");
        when(resultSet.getString("options")).thenReturn("{}");
        when(resultSet.getString("status")).thenReturn("PENDING");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));

        Task task = JdbcTaskRepository.mapTask(resultSet, mapper);
        assertEquals(TaskStatus.PENDING, task.status());
        assertNull(task.providerId());
        assertNull(task.modelId());
        assertNull(task.checkpoint());
        assertEquals(0, task.attemptCount());
    }

    @Test
    void mapTaskRejectsMalformedOptions() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("task_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("canvas_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("prompt")).thenReturn("prompt");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getString("status")).thenReturn("PENDING");
        when(resultSet.getString("options")).thenReturn("{bad");
        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> JdbcTaskRepository.mapTask(resultSet, mapper)).errorCode());
    }

    @Test
    void mapTaskRejectsMalformedCheckpoint() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("task_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("canvas_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("prompt")).thenReturn("prompt");
        when(resultSet.getString("options")).thenReturn("{}");
        when(resultSet.getString("status")).thenReturn("PENDING");
        when(resultSet.getString("checkpoint")).thenReturn("{bad");
        when(resultSet.getObject("created_at", OffsetDateTime.class))
                .thenReturn(CREATED_AT.atOffset(ZoneOffset.UTC));
        assertEquals(CommunalErrorCode.INTERNAL_ERROR,
                assertThrows(BizException.class, () -> JdbcTaskRepository.mapTask(resultSet, mapper)).errorCode());
    }

    @Test
    void saveWritesTaskRowWithProviderModelCheckpointAndAttempts() {
        when(spec.update()).thenReturn(1);
        Task task = new Task(Id.generate(), Id.generate(), 1, "prompt", "openai", "gpt-image-1", Map.of(),
                TaskStatus.PENDING, null, checkpoint(), 2, CREATED_AT);
        repository.save(task);
        verify(spec).update();
        verify(spec).param("providerId", "openai");
        verify(spec).param("modelId", "gpt-image-1");
        verify(spec).param("status", "PENDING");
        verify(spec).param("options", "{}");
        verify(spec).param("checkpoint", CHECKPOINT_JSON);
        verify(spec).param("attemptCount", 2);
    }

    @Test
    void saveWritesNullProviderModelAndCheckpointWhenAbsent() {
        when(spec.update()).thenReturn(1);
        Task task = new Task(Id.generate(), Id.generate(), 1, "prompt", null, null, Map.of(),
                TaskStatus.PENDING, null, null, 0, CREATED_AT);
        repository.save(task);
        verify(spec).param(eq("providerId"), isNull());
        verify(spec).param(eq("modelId"), isNull());
        verify(spec).param(eq("checkpoint"), isNull());
        verify(spec).param("attemptCount", 0);
    }

    @Test
    void findActiveByCanvasQueriesTheNonTerminalStatesOfTheCanvas() {
        Id canvasId = Id.generate();
        Task active = new Task(Id.generate(), canvasId, 1, "prompt", "openai", "gpt-image-1", Map.of(),
                TaskStatus.RUNNING, null, null, 1, CREATED_AT);
        JdbcClient.MappedQuerySpec<Task> query = mappedQuery(List.of(active));
        doReturn(query).when(spec).query(any(RowMapper.class));

        List<Task> found = repository.findActiveByCanvas(canvasId);

        assertEquals(List.of(active), found);
        verify(spec).param("canvasId", UUID.fromString(canvasId.value()));
    }

    @Test
    void findActiveByCanvasReturnsAnEmptyListWhenTheCanvasIsIdle() {
        JdbcClient.MappedQuerySpec<Task> query = mappedQuery(List.of());
        doReturn(query).when(spec).query(any(RowMapper.class));

        assertEquals(List.of(), repository.findActiveByCanvas(Id.generate()));
    }

    private static TaskCheckpoint checkpoint() {
        return new TaskCheckpoint(List.of("provider-1"),
                List.of(new CheckpointArtifact("file:///a.png", SHA, 10L)), "resume-1", CHECKPOINT_AT);
    }

    @SuppressWarnings("unchecked")
    private static JdbcClient.MappedQuerySpec<Task> mappedQuery(List<Task> tasks) {
        JdbcClient.MappedQuerySpec<Task> query = mock(JdbcClient.MappedQuerySpec.class);
        when(query.list()).thenReturn(tasks);
        return query;
    }

    private static ObjectMapper mapperWithInstants() {
        SimpleModule module = new SimpleModule();
        module.addSerializer(Instant.class, new JsonSerializer<>() {
            @Override
            public void serialize(Instant value, JsonGenerator generator, SerializerProvider provider)
                    throws IOException {
                generator.writeString(value.toString());
            }
        });
        module.addDeserializer(Instant.class, new JsonDeserializer<>() {
            @Override
            public Instant deserialize(JsonParser parser, DeserializationContext context) throws IOException {
                return Instant.parse(parser.getText());
            }
        });
        return new ObjectMapper().registerModule(module);
    }
}
