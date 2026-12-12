package cn.tolim.righthand.infra.billing;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.billing.BillingLimit;
import cn.tolim.righthand.domain.billing.BillingPeriod;
import cn.tolim.righthand.infra.usage.JdbcUsageQuery;
import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.springframework.jdbc.core.simple.JdbcClient;
import org.springframework.jdbc.datasource.DriverManagerDataSource;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.math.BigDecimal;
import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class BillingLimitsPostgresTest {

    private static final Instant NOW = Instant.parse("2026-12-11T12:00:00Z");

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcBillingLimitRepository repository;

    @BeforeAll
    static void migrateSchema() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        repository = new JdbcBillingLimitRepository(jdbc);
    }

    @Test
    void migrationsSeedTheDefaultEnterpriseWallet() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement(
                     "select currency, balance_minor from wallets where wallet_id = ?")) {
            query.setObject(1, UUID.fromString("00000000-0000-0000-0000-000000000001"));
            try (ResultSet resultSet = query.executeQuery()) {
                assertTrue(resultSet.next(), "default wallet must be seeded");
                assertEquals("CNY", resultSet.getString("currency"));
                assertEquals(0L, resultSet.getLong("balance_minor"));
            }
        }
    }

    @Test
    void upsertCreatesALimitAndListsItByPeriod() throws SQLException {
        Id walletId = wallet();

        repository.upsert(new BillingLimit(Id.generate(), walletId, BillingPeriod.WEEKLY, new BigDecimal("50.00"),
                NOW, NOW));

        List<BillingLimit> stored = repository.findByWallet(walletId);
        assertEquals(1, stored.size());
        assertEquals(BillingPeriod.WEEKLY, stored.get(0).period());
        assertEquals("50.00", stored.get(0).amount().toPlainString());
    }

    @Test
    void upsertKeepsTheOriginalIdentityOfAnExistingPeriod() throws SQLException {
        Id walletId = wallet();
        Id limitId = Id.generate();
        repository.upsert(new BillingLimit(limitId, walletId, BillingPeriod.DAILY, new BigDecimal("10.00"),
                NOW.minusSeconds(60), NOW.minusSeconds(60)));

        repository.upsert(new BillingLimit(Id.generate(), walletId, BillingPeriod.DAILY, new BigDecimal("25.00"),
                NOW, NOW));

        List<BillingLimit> stored = repository.findByWallet(walletId);
        assertEquals(1, stored.size());
        assertEquals(limitId, stored.get(0).limitId());
        assertEquals(NOW.minusSeconds(60), stored.get(0).createdAt());
        assertEquals(NOW, stored.get(0).updatedAt());
        assertEquals("25.00", stored.get(0).amount().toPlainString());
    }

    @Test
    void limitsAreScopedPerWalletAndOrderedByPeriod() throws SQLException {
        Id walletId = wallet();
        Id otherWalletId = wallet();
        repository.upsert(new BillingLimit(Id.generate(), walletId, BillingPeriod.MONTHLY, new BigDecimal("200.00"),
                NOW, NOW));
        repository.upsert(new BillingLimit(Id.generate(), walletId, BillingPeriod.DAILY, new BigDecimal("10.00"),
                NOW, NOW));
        repository.upsert(new BillingLimit(Id.generate(), otherWalletId, BillingPeriod.WEEKLY,
                new BigDecimal("50.00"), NOW, NOW));

        assertEquals(List.of(BillingPeriod.DAILY, BillingPeriod.MONTHLY),
                repository.findByWallet(walletId).stream().map(BillingLimit::period).toList());
        assertEquals(List.of(BillingPeriod.WEEKLY),
                repository.findByWallet(otherWalletId).stream().map(BillingLimit::period).toList());
    }

    @Test
    void theCurrentPeriodSpendDecidesWhetherAScheduledAmountExceedsTheLimit() throws SQLException {
        Id walletId = wallet();
        repository.upsert(new BillingLimit(Id.generate(), walletId, BillingPeriod.DAILY, new BigDecimal("10.00"),
                NOW, NOW));
        BillingLimit limit = repository.findByWallet(walletId).get(0);
        insertLedger(walletId, "RESERVED", 500L, "2026-12-11T01:00:00Z");
        insertLedger(walletId, "SETTLED", 300L, "2026-12-11T02:00:00Z");
        insertLedger(walletId, "RELEASED", 400L, "2026-12-11T03:00:00Z");
        insertLedger(walletId, "RESERVED", 900L, "2026-12-10T23:59:00Z");
        var window = limit.period().window(NOW);
        long spentMinor = new JdbcUsageQuery(jdbc).spentMinor(walletId, window.startInclusive(),
                window.endExclusive());

        assertEquals(800L, spentMinor);
        assertFalse(limit.wouldExceed(spentMinor, 200L));
        assertTrue(limit.wouldExceed(spentMinor, 201L));
    }

    private static Id wallet() throws SQLException {
        Id walletId = Id.generate();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into wallets (wallet_id, currency, balance_minor, updated_at)
                     values (?, 'CNY', 100000, now())
                     """)) {
            insert.setObject(1, UUID.fromString(walletId.value()));
            insert.executeUpdate();
        }
        return walletId;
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
