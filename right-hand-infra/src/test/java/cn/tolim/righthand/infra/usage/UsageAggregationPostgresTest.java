package cn.tolim.righthand.infra.usage;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.domain.usage.UsageSummary;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.SQLException;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;

@Testcontainers(disabledWithoutDocker = true)
class UsageAggregationPostgresTest {

    private static final Instant WINDOW_FROM = Instant.parse("2026-12-10T00:00:00Z");
    private static final Instant WINDOW_TO = Instant.parse("2026-12-13T00:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcUsageQuery query;
    private static Id walletId;
    private static Id otherWalletId;

    @BeforeAll
    static void migrateAndSeed() throws SQLException {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        query = new JdbcUsageQuery(jdbc);
        walletId = Id.generate();
        otherWalletId = Id.generate();
        insertWallet(walletId);
        insertWallet(otherWalletId);
        insertTask("SUCCEEDED", null, "{}", "2026-12-10T05:00:00Z");
        insertTask("FAILED", "AGENT_FAILED", "{\"kind\": \"media\"}", "2026-12-11T23:59:00Z");
        insertTask("CANCELLED", null, "{\"kind\": \" MEDIA \"}", "2026-12-12T00:00:00Z");
        insertTask("RUNNING", null, "{\"kind\": \"media-async\"}", "2026-12-12T06:00:00Z");
        insertTask("RETRYING", null, "{}", "2026-12-09T23:59:00Z");
        insertTask("SUCCEEDED", null, "{\"kind\": \"media\"}", "2026-12-13T00:00:00Z");
        insertLedger(walletId, "RESERVED", 300L, "2026-12-10T10:00:00Z");
        insertLedger(walletId, "SETTLED", 500L, "2026-12-11T10:00:00Z");
        insertLedger(walletId, "RELEASED", 200L, "2026-12-12T10:00:00Z");
        insertLedger(walletId, "RESERVED", 900L, "2026-12-09T10:00:00Z");
        insertLedger(otherWalletId, "RESERVED", 700L, "2026-12-11T10:00:00Z");
    }

    @Test
    void summaryCountsTasksStatusesAndMediaInsideTheWindow() {
        assertEquals(new UsageSummary(4, 1, 1, 1, 0, 2, 300L, 500L, 200L),
                query.summary(walletId, WINDOW_FROM, WINDOW_TO));
    }

    @Test
    void summaryScopesCreditsToTheRequestedWallet() {
        assertEquals(new UsageSummary(4, 1, 1, 1, 0, 2, 700L, 0L, 0L),
                query.summary(otherWalletId, WINDOW_FROM, WINDOW_TO));
    }

    @Test
    void summaryOfAnEmptyWindowCountsNothing() {
        assertEquals(new UsageSummary(0, 0, 0, 0, 0, 0, 0L, 0L, 0L),
                query.summary(walletId, Instant.parse("2030-01-01T00:00:00Z"),
                        Instant.parse("2030-01-02T00:00:00Z")));
    }

    @Test
    void dailyTaskCountsBucketByUtcDayInAscendingOrder() {
        List<DailyTaskCount> series = query.dailyTaskCounts(WINDOW_FROM, WINDOW_TO);

        assertEquals(List.of(
                new DailyTaskCount(LocalDate.parse("2026-12-10"), 1, 1, 0, 0, 0, 0),
                new DailyTaskCount(LocalDate.parse("2026-12-11"), 1, 0, 1, 0, 0, 1),
                new DailyTaskCount(LocalDate.parse("2026-12-12"), 2, 0, 0, 1, 0, 1)), series);
    }

    @Test
    void spentMinorCountsReservedAndSettledRowsOnly() {
        assertEquals(800L, query.spentMinor(walletId, WINDOW_FROM, WINDOW_TO));
    }

    private static void insertWallet(Id wallet) throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into wallets (wallet_id, currency, balance_minor, updated_at)
                     values (?, 'CNY', 100000, now())
                     """)) {
            insert.setObject(1, UUID.fromString(wallet.value()));
            insert.executeUpdate();
        }
    }

    private static void insertTask(String status, String failureCode, String options, String createdAt)
            throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into tasks (task_id, canvas_id, canvas_version, prompt, options, status, failure_code,
                                        created_at, updated_at)
                     values (?, ?, 0, 'prompt', cast(? as jsonb), ?, ?, ?, ?)
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, insertCanvas());
            insert.setString(3, options);
            insert.setString(4, status);
            insert.setString(5, failureCode);
            OffsetDateTime createdAtValue = Instant.parse(createdAt).atOffset(ZoneOffset.UTC);
            insert.setObject(6, createdAtValue);
            insert.setObject(7, createdAtValue);
            insert.executeUpdate();
        }
    }

    private static UUID insertCanvas() throws SQLException {
        UUID canvasId = UUID.randomUUID();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                     values (?, 0, '[]'::jsonb, '[]'::jsonb, now(), now())
                     """)) {
            insert.setObject(1, canvasId);
            insert.executeUpdate();
        }
        return canvasId;
    }

    private static void insertLedger(Id wallet, String state, long amountMinor, String createdAt)
            throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into wallet_ledger (ledger_id, wallet_id, task_id, amount_minor, currency, state,
                                                created_at, updated_at)
                     values (?, ?, ?, ?, 'CNY', ?, ?, ?)
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, UUID.fromString(wallet.value()));
            insert.setObject(3, UUID.randomUUID());
            insert.setLong(4, amountMinor);
            insert.setString(5, state);
            OffsetDateTime createdAtValue = Instant.parse(createdAt).atOffset(ZoneOffset.UTC);
            insert.setObject(6, createdAtValue);
            insert.setObject(7, createdAtValue);
            insert.executeUpdate();
        }
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
