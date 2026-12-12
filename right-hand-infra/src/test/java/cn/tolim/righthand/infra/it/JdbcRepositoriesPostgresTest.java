package cn.tolim.righthand.infra.it;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.asset.MediaAsset;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.canvas.CanvasComment;
import cn.tolim.righthand.domain.canvas.CanvasCommentStatus;
import cn.tolim.righthand.domain.canvas.CanvasDocument;
import cn.tolim.righthand.domain.canvas.CanvasEdge;
import cn.tolim.righthand.domain.canvas.CanvasNode;
import cn.tolim.righthand.domain.canvas.CanvasShare;
import cn.tolim.righthand.domain.canvas.CanvasShareField;
import cn.tolim.righthand.domain.canvas.CanvasTemplate;
import cn.tolim.righthand.domain.canvas.NodeMediaVersion;
import cn.tolim.righthand.domain.canvas.OperationReceipt;
import cn.tolim.righthand.domain.media.SubjectProfile;
import cn.tolim.righthand.domain.media.VoiceProfile;
import cn.tolim.righthand.domain.media.VoiceProfileStatus;
import cn.tolim.righthand.domain.task.CheckpointArtifact;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import cn.tolim.righthand.infra.asset.JdbcAssetRepository;
import cn.tolim.righthand.infra.canvas.CanvasCodec;
import cn.tolim.righthand.infra.canvas.JdbcCanvasCommentRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasRepository;
import cn.tolim.righthand.infra.canvas.JdbcCanvasTemplateRepository;
import cn.tolim.righthand.infra.canvas.JdbcNodeMediaVersionRepository;
import cn.tolim.righthand.infra.canvas.JdbcOperationLogRepository;
import cn.tolim.righthand.infra.canvas.JdbcShareRepository;
import cn.tolim.righthand.infra.media.JdbcSubjectProfileRepository;
import cn.tolim.righthand.infra.media.JdbcVoiceProfileRepository;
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
import java.util.Set;
import java.util.UUID;
import java.util.stream.Collectors;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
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
        Task task = new Task(Id.generate(), canvas().id(), 4, "draw a cat", "openai", "gpt-image-1",
                Map.of("size", "1024x1024"), TaskStatus.PENDING, null, checkpoint(), 2, CREATED_AT);

        repository.save(task);

        assertEquals(Optional.of(task), repository.findById(task.taskId()));
    }

    @Test
    void taskRepositoryRoundTripsTheFailureOfFailedTasks() {
        JdbcTaskRepository repository = new JdbcTaskRepository(jdbc, mapperWithInstants());
        Task failed = new Task(Id.generate(), canvas().id(), 2, "draw a cat", "openai", "gpt-image-1", Map.of(),
                TaskStatus.FAILED, new TaskFailure("AGENT_FAILED", "upstream timeout"), null, 1, CREATED_AT);

        repository.save(failed);

        Task reloaded = repository.findById(failed.taskId()).orElseThrow();
        assertEquals(TaskStatus.FAILED, reloaded.status());
        assertEquals(new TaskFailure("AGENT_FAILED", "upstream timeout"), reloaded.failure());
        assertEquals(failed, reloaded);
    }

    @Test
    void taskRepositorySearchesByStatusProviderAndModelAndSummarizesCounts() {
        JdbcTaskRepository repository = new JdbcTaskRepository(jdbc, mapperWithInstants());
        Id canvasId = canvas().id();
        Id otherCanvasId = canvas().id();
        repository.save(task(canvasId, TaskStatus.PENDING, "openai", "gpt-image-1"));
        repository.save(task(canvasId, TaskStatus.RUNNING, "openai", "gpt-image-1"));
        repository.save(task(canvasId, TaskStatus.FAILED, "stability", "sdxl"));
        repository.save(task(otherCanvasId, TaskStatus.SUCCEEDED, "openai", "gpt-image-1"));

        assertEquals(2, repository.search(new TaskSearchCriteria(canvasId, Set.of(), "openai", null),
                PageRequest.of(0, 10)).total());
        assertEquals(1, repository.search(new TaskSearchCriteria(canvasId, Set.of(TaskStatus.FAILED), null, "sdxl"),
                PageRequest.of(0, 10)).total());
        assertEquals(0, repository.search(new TaskSearchCriteria(canvasId, Set.of(TaskStatus.SUCCEEDED), null, null),
                PageRequest.of(0, 10)).total());
        assertEquals(Set.of(TaskStatus.PENDING, TaskStatus.RUNNING),
                repository.findActiveByCanvases(List.of(canvasId, otherCanvasId)).stream()
                        .map(Task::status)
                        .collect(Collectors.toSet()));
        assertEquals(List.of(), repository.findActiveByCanvases(List.of(otherCanvasId)));
        assertEquals(new TaskStatusSummary(1, 1, 0, 0, 1, 0, 3), repository.summarize(canvasId));
        assertEquals(new TaskStatusSummary(1, 1, 0, 1, 1, 0, 4), repository.summarize(null));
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
    void canvasRepositoryChecksExistenceWithoutLoadingTheCanvas() {
        JdbcCanvasRepository repository = new JdbcCanvasRepository(jdbc, new CanvasCodec(new ObjectMapper()));
        Canvas created = new Canvas(Id.generate(), 0,
                List.of(new CanvasNode(Id.generate(), "text", 1, 2, 120, 40, Map.of("content", "hello"))),
                List.of());
        repository.save(created, -1);

        assertTrue(repository.exists(created.id()));
        assertFalse(repository.exists(Id.generate()));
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

    @Test
    void shareRepositoryRoundTripsTheFieldWhitelist() {
        JdbcShareRepository repository = new JdbcShareRepository(jdbc);
        CanvasShare share = new CanvasShare(Id.generate(), canvas().id(), "a".repeat(43), CREATED_AT, null,
                Set.of(CanvasShareField.TITLE, CanvasShareField.NODES));

        repository.save(share);

        CanvasShare reloaded = repository.findByToken(share.token()).orElseThrow();
        assertEquals(share, reloaded);
        assertEquals(Set.of(CanvasShareField.TITLE, CanvasShareField.NODES), reloaded.fields());
    }

    @Test
    void commentRepositoryRoundTripsThreadsAndResolves() {
        Id canvasId = canvas().id();
        JdbcCanvasCommentRepository repository = new JdbcCanvasCommentRepository(jdbc);
        Id nodeId = Id.generate();
        CanvasComment root = new CanvasComment(Id.generate(), canvasId, nodeId, null, "author", "hello",
                CanvasCommentStatus.OPEN, CREATED_AT, CREATED_AT);
        CanvasComment reply = new CanvasComment(Id.generate(), canvasId, nodeId, root.commentId(), "reviewer",
                "agreed", CanvasCommentStatus.OPEN, CREATED_AT.plusSeconds(1), CREATED_AT.plusSeconds(1));

        repository.save(root);
        repository.save(reply);

        assertEquals(Optional.of(reply), repository.findById(canvasId, reply.commentId()));
        assertEquals(List.of(reply, root), repository.findByCanvas(canvasId, nodeId, null, 10, 0));
        assertEquals(List.of(root), repository.findByCanvas(canvasId, nodeId, null, 10, 1));
        assertEquals(2, repository.countByCanvas(canvasId, null, null));
        assertTrue(repository.updateStatus(canvasId, root.commentId(), CanvasCommentStatus.RESOLVED,
                CREATED_AT.plusSeconds(2)));
        assertEquals(1, repository.countByCanvas(canvasId, null, CanvasCommentStatus.RESOLVED));
        assertEquals(List.of(root.resolvedAt(CREATED_AT.plusSeconds(2))),
                repository.findByCanvas(canvasId, nodeId, CanvasCommentStatus.RESOLVED, 10, 0));
        assertTrue(repository.delete(canvasId, reply.commentId()));
        assertFalse(repository.delete(canvasId, reply.commentId()));
        assertEquals(1, repository.countByCanvas(canvasId, null, null));
    }

    @Test
    void mediaVersionRepositoryNumbersVersionsPerNodeAndPrunesOlderOnes() {
        Id canvasId = canvas().id();
        Id nodeId = Id.generate();
        JdbcNodeMediaVersionRepository repository = new JdbcNodeMediaVersionRepository(jdbc);
        for (int number = 1; number <= 3; number++) {
            repository.save(new NodeMediaVersion(Id.generate(), canvasId, nodeId, Id.generate(), "image/png",
                    number, "author", CREATED_AT.plusSeconds(number)));
        }

        assertEquals(3, repository.maxVersion(canvasId, nodeId));
        assertEquals(3, repository.countByNode(canvasId, nodeId));
        assertEquals(List.of(3, 2), repository.findByNode(canvasId, nodeId, 2, 0).stream()
                .map(NodeMediaVersion::version)
                .toList());
        assertEquals(1, repository.pruneBelow(canvasId, nodeId, 2));
        assertEquals(2, repository.countByNode(canvasId, nodeId));
        assertEquals(0, repository.maxVersion(canvasId, Id.generate()));
        assertEquals(0, repository.pruneBelow(canvasId, nodeId, 1));
    }

    @Test
    void templateRepositoryRoundTripsTheSnapshotAndDocument() {
        JdbcCanvasTemplateRepository repository = new JdbcCanvasTemplateRepository(jdbc,
                new CanvasCodec(new ObjectMapper()));
        Id templateId = Id.generate();
        Id source = Id.generate();
        Id target = Id.generate();
        CanvasTemplate template = new CanvasTemplate(templateId, "Starter", "A starter board", "general",
                new Canvas(templateId, 0,
                        List.of(new CanvasNode(source, "text", 1, 2, 120, 40, Map.of("content", "hello")),
                                new CanvasNode(target, "image", 5, 6, 80, 80, Map.of())),
                        List.of(new CanvasEdge(Id.generate(), source, target, "connects", Map.of()))),
                new CanvasDocument("Board", Map.of("x", 1, "y", 2, "zoom", 3)),
                CREATED_AT);

        repository.save(template);

        assertEquals(Optional.of(template), repository.findById(templateId));
        assertTrue(repository.findAll(50, 0).stream()
                .anyMatch(stored -> stored.templateId().equals(templateId)));
        assertTrue(repository.count() >= 1);
        assertTrue(repository.delete(templateId));
        assertFalse(repository.delete(templateId));
    }

    @Test
    void voiceProfileRepositoryRoundTripsAndPaginatesNewestFirst() {
        JdbcVoiceProfileRepository repository = new JdbcVoiceProfileRepository(jdbc);
        Id sampleAssetId = asset();
        VoiceProfile oldest = new VoiceProfile(Id.generate(), "Oldest", "openai", "tts-1", sampleAssetId,
                VoiceProfileStatus.PENDING, CREATED_AT);
        VoiceProfile middle = new VoiceProfile(Id.generate(), "Middle", "openai", "tts-1", null,
                VoiceProfileStatus.DISABLED, CREATED_AT.plusSeconds(1));
        VoiceProfile newest = new VoiceProfile(Id.generate(), "Newest", "openai", "tts-1", null,
                VoiceProfileStatus.READY, CREATED_AT.plusSeconds(2));

        repository.save(oldest);
        repository.save(middle);
        repository.save(newest);

        assertEquals(Optional.of(oldest), repository.findById(oldest.voiceProfileId()));
        assertEquals(3, repository.count());
        assertEquals(List.of(newest, middle), repository.findAll(2, 0));
        assertEquals(List.of(oldest), repository.findAll(2, 2));
        assertTrue(repository.delete(middle.voiceProfileId()));
        assertFalse(repository.delete(middle.voiceProfileId()));
        assertEquals(2, repository.count());
    }

    @Test
    void subjectProfileRepositoryRoundTripsOrderedReferencesAndCascades() {
        JdbcSubjectProfileRepository repository = new JdbcSubjectProfileRepository(jdbc);
        Id firstAssetId = asset();
        Id secondAssetId = asset();
        SubjectProfile profile = new SubjectProfile(Id.generate(), "Hero", "A recurring hero",
                List.of(secondAssetId, firstAssetId), CREATED_AT);

        repository.save(profile);

        SubjectProfile reloaded = repository.findById(profile.subjectProfileId()).orElseThrow();
        assertEquals(profile, reloaded);
        assertEquals(List.of(secondAssetId, firstAssetId), reloaded.assetIds());
        assertEquals(List.of(profile), repository.findAll(10, 0));
        assertEquals(1, repository.count());
        assertTrue(repository.delete(profile.subjectProfileId()));
        assertFalse(repository.delete(profile.subjectProfileId()));
        assertEquals(0, repository.count());
    }

    private static Task task(Id canvasId, TaskStatus status, String providerId, String modelId) {
        TaskFailure failure = status == TaskStatus.FAILED ? new TaskFailure("AGENT_FAILED", "boom") : null;
        return new Task(Id.generate(), canvasId, 1, "draw a cat", providerId, modelId, Map.of(), status, failure,
                null, 0, CREATED_AT);
    }

    private static Id asset() {
        MediaAsset asset = new MediaAsset(Id.generate(), null, null, "memory://assets/" + UUID.randomUUID(),
                "image/png", 10L, 1, 1, null, SHA, CREATED_AT);
        new JdbcAssetRepository(jdbc).save(asset);
        return asset.assetId();
    }

    private static Canvas canvas() {
        Canvas canvas = new Canvas(Id.generate(), 0, List.of(), List.of());
        new JdbcCanvasRepository(jdbc, new CanvasCodec(new ObjectMapper())).save(canvas, -1);
        return canvas;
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
