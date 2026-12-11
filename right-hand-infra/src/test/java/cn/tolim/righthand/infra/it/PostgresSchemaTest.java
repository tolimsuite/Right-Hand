package cn.tolim.righthand.infra.it;

import org.flywaydb.core.Flyway;
import org.junit.jupiter.api.BeforeAll;
import org.junit.jupiter.api.Test;
import org.testcontainers.junit.jupiter.Container;
import org.testcontainers.junit.jupiter.Testcontainers;
import org.testcontainers.postgresql.PostgreSQLContainer;

import java.sql.Connection;
import java.sql.DriverManager;
import java.sql.PreparedStatement;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class PostgresSchemaTest {

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    @BeforeAll
    static void migrateSchema() {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
    }

    @Test
    void migrationsCreateTheTaskCanvasWalletAndApprovalTables() throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select table_name from information_schema.tables
                     where table_schema = 'public'
                       and table_name in ('agent_approvals', 'canvases', 'tasks', 'wallet_credits')
                     order by table_name
                     """);
             ResultSet resultSet = query.executeQuery()) {
            while (resultSet.next()) {
                tables.add(resultSet.getString("table_name"));
            }
        }
        assertEquals(List.of("agent_approvals", "canvases", "tasks", "wallet_credits"), tables);
    }

    @Test
    void tasksAcceptTheCancelledStatus() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into tasks (task_id, canvas_id, canvas_version, prompt, status, created_at, updated_at)
                     values (?, ?, 0, 'prompt', 'CANCELLED', now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, UUID.randomUUID());
            assertEquals(1, insert.executeUpdate());
        }
    }

    @Test
    void failedTasksRequireAFailureCode() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into tasks (task_id, canvas_id, canvas_version, prompt, status, created_at, updated_at)
                     values (?, ?, 0, 'prompt', 'FAILED', now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, UUID.randomUUID());
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
            assertTrue(exception.getMessage().contains("chk_tasks_failure"));
        }
    }

    @Test
    void approvalsCarryTheRequestedOperationsPayloadColumn() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select data_type from information_schema.columns
                     where table_schema = 'public' and table_name = 'agent_approvals' and column_name = 'operations'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next(), "agent_approvals.operations must exist");
            assertEquals("jsonb", resultSet.getString("data_type"));
        }
    }

    @Test
    void mediaAssetsCarryASoftDeleteMarkerAndItsIndex() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select data_type from information_schema.columns
                     where table_schema = 'public' and table_name = 'media_assets' and column_name = 'deleted_at'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next(), "media_assets.deleted_at must exist");
            assertEquals("timestamp with time zone", resultSet.getString("data_type"));
        }
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select count(*) from pg_indexes
                     where schemaname = 'public' and indexname = 'idx_media_assets_deleted_at'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
