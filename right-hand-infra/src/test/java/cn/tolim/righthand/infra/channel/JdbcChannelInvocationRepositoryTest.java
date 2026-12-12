package cn.tolim.righthand.infra.channel;

import cn.tolim.righthand.communal.dictionary.ChannelCapability;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.channel.ChannelInvocation;
import cn.tolim.righthand.domain.channel.ChannelInvocationSummary;
import cn.tolim.righthand.domain.channel.ChannelInvocationUsage;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.time.Instant;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;

@Testcontainers(disabledWithoutDocker = true)
class JdbcChannelInvocationRepositoryTest {

    private static final Instant NOW = Instant.parse("2026-12-12T00:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcChannelInvocationRepository repository;

    @BeforeAll
    static void migrateAndOpenClient() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        repository = new JdbcChannelInvocationRepository(jdbc);
    }

    @BeforeEach
    void clearInvocations() {
        jdbc.sql("delete from channel_invocations").update();
    }

    @Test
    void channelSummaryAggregatesTheWindowPerChannelAndModel() {
        Id taskId = taskId();
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId, true, 100L, null, NOW);
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId, false, 300L, "PROVIDER_TIMEOUT",
                NOW.plusSeconds(10));
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId, true, 200L, null, NOW.plusSeconds(20));
        record("flux", "gpt-image-2", ChannelCapability.IMAGE, taskId, true, 500L, null, NOW.plusSeconds(5));
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId, false, 900L, "PROVIDER_ERROR",
                NOW.minusSeconds(86_400));

        List<ChannelInvocationSummary> summary = repository.channelSummary(NOW.minusSeconds(3_600));

        assertEquals(2, summary.size());
        ChannelInvocationSummary first = summary.get(0);
        assertEquals("flux", first.channelName());
        assertEquals("gpt-image-2", first.modelId());
        assertEquals(1, first.invocations());
        assertEquals(1, first.successes());
        assertEquals(0, first.failures());
        assertEquals(500L, first.averageLatencyMs());
        assertEquals(NOW.plusSeconds(5), first.lastSuccessAt());
        assertNull(first.lastFailureAt());
        ChannelInvocationSummary second = summary.get(1);
        assertEquals("openai", second.channelName());
        assertEquals("gpt-image-1", second.modelId());
        assertEquals(3, second.invocations());
        assertEquals(2, second.successes());
        assertEquals(1, second.failures());
        assertEquals(200L, second.averageLatencyMs());
        assertEquals(0.6667, second.successRate());
        assertEquals(NOW.plusSeconds(20), second.lastSuccessAt());
        assertEquals(NOW.plusSeconds(10), second.lastFailureAt());
    }

    @Test
    void capabilityUsageAggregatesTheWindowPerChannelAndCapability() {
        Id taskId = taskId();
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId, true, 100L, null, NOW);
        record("openai", "veo-1", ChannelCapability.VIDEO, taskId, false, 300L, "PROVIDER_REJECTED",
                NOW.plusSeconds(5));
        record("openai", "veo-2", ChannelCapability.VIDEO, taskId, true, 900L, null, NOW.plusSeconds(10));

        List<ChannelInvocationUsage> usage = repository.capabilityUsage(NOW.minusSeconds(3_600));

        assertEquals(2, usage.size());
        assertEquals(new ChannelInvocationUsage("openai", ChannelCapability.IMAGE, 1, 1, 0, 100L), usage.get(0));
        assertEquals(new ChannelInvocationUsage("openai", ChannelCapability.VIDEO, 2, 1, 1, 600L), usage.get(1));
    }

    @Test
    void anEmptyWindowAggregatesToNoRows() {
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId(), true, 100L, null, NOW);

        assertEquals(List.of(), repository.channelSummary(NOW.plusSeconds(1)));
        assertEquals(List.of(), repository.capabilityUsage(NOW.plusSeconds(1)));
    }

    @Test
    void deletingTheTaskDetachesTheInvocationWithoutLosingIt() {
        Id taskId = taskId();
        record("openai", "gpt-image-1", ChannelCapability.IMAGE, taskId, true, 100L, null, NOW);

        jdbc.sql("delete from tasks where task_id = :taskId")
                .param("taskId", UUID.fromString(taskId.value()))
                .update();

        Long detached = jdbc.sql("select count(*) from channel_invocations where task_id is null")
                .query(Long.class)
                .single();
        assertEquals(1L, detached);
        assertEquals(1, repository.channelSummary(NOW.minusSeconds(3_600)).size());
    }

    private static void record(String channelName, String modelId, ChannelCapability capability, Id taskId,
                               boolean success, long latencyMs, String errorCode, Instant createdAt) {
        repository.record(new ChannelInvocation(Id.generate(), channelName, modelId, capability, taskId, success,
                latencyMs, errorCode, createdAt));
    }

    private static Id taskId() {
        UUID canvasId = UUID.randomUUID();
        jdbc.sql("""
                        insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                        values (:canvasId, 0, '[]'::jsonb, '[]'::jsonb, now(), now())
                        """)
                .param("canvasId", canvasId)
                .update();
        UUID taskId = UUID.randomUUID();
        jdbc.sql("""
                        insert into tasks (task_id, canvas_id, canvas_version, prompt, status, created_at, updated_at)
                        values (:taskId, :canvasId, 0, 'prompt', 'PENDING', now(), now())
                        """)
                .param("taskId", taskId)
                .param("canvasId", canvasId)
                .update();
        return Id.of(taskId.toString());
    }
}
