package cn.tolim.righthand.infra.it;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.infra.canvas.CanvasCodec;
import cn.tolim.righthand.infra.canvas.JdbcCanvasRepository;
import cn.tolim.righthand.infra.canvas.JdbcOperationLogRepository;
import cn.tolim.righthand.infra.task.JdbcTaskRepository;
import com.fasterxml.jackson.core.JsonGenerator;
import com.fasterxml.jackson.core.JsonParser;
import com.fasterxml.jackson.databind.DeserializationContext;
import com.fasterxml.jackson.databind.JsonDeserializer;
import com.fasterxml.jackson.databind.JsonSerializer;
import com.fasterxml.jackson.databind.ObjectMapper;
import com.fasterxml.jackson.databind.SerializerProvider;
import com.fasterxml.jackson.databind.module.SimpleModule;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.io.IOException;
import java.time.Instant;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class JdbcRepositoriesPostgresTest {

    private static final Instant CREATED_AT = Instant.parse("2026-12-11T00:00:00Z");
    private static final Instant CHECKPOINT_AT = Instant.parse("2026-12-11T01:00:00Z");
    private static final String SHA = "a".repeat(64);

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;

    @BeforeAll
    static void migrateAndOpenClient() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
    }

    @Test
    void taskRepositoryRoundTripsPendingTasksWithProviderModelCheckpointAndAttempts() {
        JdbcTaskRepository repository = new JdbcTaskRepository(jdbc, mapperWithInstants());
        Task task = new Task(Id.generate(), Id.generate(), 4, "draw a cat", "openai", "gpt-image-1",
                Map.of("size", "1024x1024"), TaskStatus.PENDING, null, checkpoint(), 2, CREATED_AT);

        repository.save(task);

        assertEquals(Optional.of(task), repository.findById(task.taskId()));
    }

    @Test
    void taskRepositoryRoundTripsTheFailureOfFailedTasks() {
        JdbcTaskRepository repository = new JdbcTaskRepository(jdbc, mapperWithInstants());
        Task failed = new Task(Id.generate(), Id.generate(), 2, "draw a cat", "openai", "gpt-image-1", Map.of(),
                TaskStatus.FAILED, new TaskFailure("AGENT_FAILED", "upstream timeout"), null, 1, CREATED_AT);

        repository.save(failed);

        Task reloaded = repository.findById(failed.taskId()).orElseThrow();
        assertEquals(TaskStatus.FAILED, reloaded.status());
        assertEquals(new TaskFailure("AGENT_FAILED", "upstream timeout"), reloaded.failure());
        assertEquals(failed, reloaded);
    }

    @Test
    void canvasRepositoryEnforcesOptimisticVersionChecks() {
        JdbcCanvasRepository repository = new JdbcCanvasRepository(jdbc, new CanvasCodec(new ObjectMapper()));
        Canvas created = new Canvas(Id.generate(), 0, List.of(), List.of());

        repository.save(created, -1);
        Canvas updated = new Canvas(created.id(), 1, List.of(), List.of());
        repository.save(updated, created.version());

        assertEquals(Optional.of(updated), repository.findById(created.id()));
        BizException conflict = assertThrows(BizException.class,
                () -> repository.save(new Canvas(created.id(), 2, List.of(), List.of()), created.version()));
        assertEquals(CommunalErrorCode.CONFLICT, conflict.errorCode());
        assertEquals("COMMUNAL_1009", conflict.code());
    }

    @Test
    void operationLogRecordsAppliedIdempotencyKeys() {
        JdbcOperationLogRepository repository = new JdbcOperationLogRepository(jdbc);
        Id canvasId = Id.generate();
        MutationId idempotencyKey = MutationId.of("mutation-" + UUID.randomUUID());
        OperationReceipt receipt = new OperationReceipt(canvasId, idempotencyKey, Id.generate(), SHA,
                Map.of("canvasVersion", 1), 0, Instant.now());

        assertTrue(repository.findReceipt(canvasId, idempotencyKey).isEmpty());
        repository.markApplied(receipt);
        OperationReceipt stored = repository.findReceipt(canvasId, idempotencyKey).orElseThrow();
        assertEquals(idempotencyKey, stored.idempotencyKey());
        assertEquals(SHA, stored.digest());
        assertEquals(Map.of("canvasVersion", 1), stored.result());
        assertEquals(0, stored.baseRevision());
    }

    private static TaskCheckpoint checkpoint() {
        return new TaskCheckpoint(List.of("provider-1"),
                List.of(new CheckpointArtifact("file:///a.png", SHA, 10L)), "resume-1", CHECKPOINT_AT);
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
