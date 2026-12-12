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
import java.util.Locale;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNull;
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
            insert.setObject(2, canvasId(connection));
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
            insert.setObject(2, canvasId(connection));
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
            assertTrue(exception.getMessage().contains("chk_tasks_failure"));
        }
    }

    @Test
    void tasksRequireAKnownCanvas() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into tasks (task_id, canvas_id, canvas_version, prompt, status, created_at, updated_at)
                     values (?, ?, 0, 'prompt', 'PENDING', now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, UUID.randomUUID());
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23503", exception.getSQLState());
            assertTrue(exception.getMessage().contains("fk_tasks_canvas"));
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

    @Test
    void canvasSharesCarryAWhitelistedFieldColumn() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select data_type from information_schema.columns
                     where table_schema = 'public' and table_name = 'canvas_shares' and column_name = 'fields'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next(), "canvas_shares.fields must exist");
            assertEquals("ARRAY", resultSet.getString("data_type"));
        }
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select count(*) from pg_constraint
                     where conname = 'chk_canvas_shares_fields'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    @Test
    void canvasSharesRejectFieldsOutsideTheWhitelist() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into canvas_shares (share_id, canvas_id, token, created_at, fields)
                     values (?, ?, ?, now(), array['annotations'])
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, canvasId(connection));
            insert.setString(3, UUID.randomUUID().toString());
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
        }
    }

    @Test
    void canvasSharesRequireAKnownCanvasAndCascadeFromIt() throws SQLException {
        try (Connection connection = open();
             PreparedStatement orphan = connection.prepareStatement("""
                     insert into canvas_shares (share_id, canvas_id, token, created_at)
                     values (?, ?, ?, now())
                     """)) {
            orphan.setObject(1, UUID.randomUUID());
            orphan.setObject(2, UUID.randomUUID());
            orphan.setString(3, UUID.randomUUID().toString());
            SQLException exception = assertThrows(SQLException.class, orphan::executeUpdate);
            assertEquals("23503", exception.getSQLState());
            assertTrue(exception.getMessage().contains("fk_canvas_shares_canvas"));
        }
        try (Connection connection = open()) {
            UUID canvasId = canvasId(connection);
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into canvas_shares (share_id, canvas_id, token, created_at)
                    values (?, ?, ?, now())
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, canvasId);
                insert.setString(3, UUID.randomUUID().toString());
                assertEquals(1, insert.executeUpdate());
            }
            try (PreparedStatement delete = connection.prepareStatement(
                    "delete from canvases where canvas_id = ?")) {
                delete.setObject(1, canvasId);
                assertEquals(1, delete.executeUpdate());
            }
            try (PreparedStatement count = connection.prepareStatement("""
                    select count(*) from canvas_shares where canvas_id = ?
                    """)) {
                count.setObject(1, canvasId);
                try (ResultSet resultSet = count.executeQuery()) {
                    assertTrue(resultSet.next());
                    assertEquals(0, resultSet.getInt(1));
                }
            }
        }
    }

    @Test
    void deletingACanvasCascadesToTasksAndDetachesMediaAssets() throws SQLException {
        try (Connection connection = open()) {
            UUID canvasId = canvasId(connection);
            UUID taskId = UUID.randomUUID();
            UUID assetId = UUID.randomUUID();
            try (PreparedStatement insertTask = connection.prepareStatement("""
                    insert into tasks (task_id, canvas_id, canvas_version, prompt, status, created_at, updated_at)
                    values (?, ?, 0, 'prompt', 'PENDING', now(), now())
                    """)) {
                insertTask.setObject(1, taskId);
                insertTask.setObject(2, canvasId);
                assertEquals(1, insertTask.executeUpdate());
            }
            try (PreparedStatement insertAsset = connection.prepareStatement("""
                    insert into media_assets (asset_id, task_id, canvas_id, uri, mime_type, size_bytes, created_at)
                    values (?, ?, ?, ?, 'image/png', 10, now())
                    """)) {
                insertAsset.setObject(1, assetId);
                insertAsset.setObject(2, taskId);
                insertAsset.setObject(3, canvasId);
                insertAsset.setString(4, "file:///assets/" + assetId);
                assertEquals(1, insertAsset.executeUpdate());
            }
            try (PreparedStatement delete = connection.prepareStatement(
                    "delete from canvases where canvas_id = ?")) {
                delete.setObject(1, canvasId);
                assertEquals(1, delete.executeUpdate());
            }
            try (PreparedStatement countTasks = connection.prepareStatement(
                    "select count(*) from tasks where canvas_id = ?")) {
                countTasks.setObject(1, canvasId);
                try (ResultSet resultSet = countTasks.executeQuery()) {
                    assertTrue(resultSet.next());
                    assertEquals(0, resultSet.getInt(1));
                }
            }
            try (PreparedStatement asset = connection.prepareStatement("""
                    select task_id, canvas_id from media_assets where asset_id = ?
                    """)) {
                asset.setObject(1, assetId);
                try (ResultSet resultSet = asset.executeQuery()) {
                    assertTrue(resultSet.next());
                    assertNull(resultSet.getObject("task_id"));
                    assertNull(resultSet.getObject("canvas_id"));
                }
            }
        }
    }

    @Test
    void migrationsCreateTheCanvasCollaborationTables() throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select table_name from information_schema.tables
                     where table_schema = 'public'
                       and table_name in ('canvas_comments', 'canvas_node_media_versions', 'canvas_templates')
                     order by table_name
                     """);
             ResultSet resultSet = query.executeQuery()) {
            while (resultSet.next()) {
                tables.add(resultSet.getString("table_name"));
            }
        }
        assertEquals(List.of("canvas_comments", "canvas_node_media_versions", "canvas_templates"), tables);
    }

    @Test
    void canvasCommentsRejectAnUnknownStatus() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into canvas_comments (comment_id, canvas_id, author_id, body, status, created_at,
                                                  updated_at)
                     values (?, ?, 'author', 'hello', 'archived', now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, canvasId(connection));
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
        }
    }

    @Test
    void canvasCommentsCascadeFromTheirCanvas() throws SQLException {
        try (Connection connection = open()) {
            UUID canvasId = canvasId(connection);
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into canvas_comments (comment_id, canvas_id, author_id, body, status, created_at,
                                                 updated_at)
                    values (?, ?, 'author', 'hello', 'open', now(), now())
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, canvasId);
                assertEquals(1, insert.executeUpdate());
            }
            try (PreparedStatement delete = connection.prepareStatement(
                    "delete from canvases where canvas_id = ?")) {
                delete.setObject(1, canvasId);
                assertEquals(1, delete.executeUpdate());
            }
            try (PreparedStatement count = connection.prepareStatement("""
                    select count(*) from canvas_comments where canvas_id = ?
                    """)) {
                count.setObject(1, canvasId);
                try (ResultSet resultSet = count.executeQuery()) {
                    assertTrue(resultSet.next());
                    assertEquals(0, resultSet.getInt(1));
                }
            }
        }
    }

    @Test
    void canvasNodeMediaVersionsRejectADuplicateNodeVersion() throws SQLException {
        try (Connection connection = open()) {
            UUID canvasId = canvasId(connection);
            UUID nodeId = UUID.randomUUID();
            insertMediaVersion(connection, canvasId, nodeId, 1);
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into canvas_node_media_versions (media_version_id, canvas_id, node_id, asset_id,
                                                           media_type, version, created_at)
                    values (?, ?, ?, ?, 'image/png', 1, now())
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, canvasId);
                insert.setObject(3, nodeId);
                insert.setObject(4, UUID.randomUUID());
                SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
                assertEquals("23505", exception.getSQLState());
            }
        }
    }

    @Test
    void canvasTemplatesKeepTheViewportAsJsonbWithDefaults() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select data_type from information_schema.columns
                     where table_schema = 'public' and table_name = 'canvas_templates' and column_name = 'viewport'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next(), "canvas_templates.viewport must exist");
            assertEquals("jsonb", resultSet.getString("data_type"));
        }
        UUID templateId = UUID.randomUUID();
        try (Connection connection = open()) {
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into canvas_templates (template_id, name, created_at) values (?, 'Starter', now())
                    """)) {
                insert.setObject(1, templateId);
                assertEquals(1, insert.executeUpdate());
            }
            try (PreparedStatement select = connection.prepareStatement("""
                    select viewport ->> 'zoom' as zoom, jsonb_array_length(nodes) as node_count,
                           jsonb_array_length(edges) as edge_count
                    from canvas_templates where template_id = ?
                    """)) {
                select.setObject(1, templateId);
                try (ResultSet resultSet = select.executeQuery()) {
                    assertTrue(resultSet.next());
                    assertEquals("1", resultSet.getString("zoom"));
                    assertEquals(0, resultSet.getInt("node_count"));
                    assertEquals(0, resultSet.getInt("edge_count"));
                }
            }
        }
    }

    @Test
    void migrationsCreateTheMediaLibraryTables() throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select table_name from information_schema.tables
                     where table_schema = 'public'
                       and table_name in ('subject_profile_assets', 'subject_profiles', 'voice_profiles')
                     order by table_name
                     """);
             ResultSet resultSet = query.executeQuery()) {
            while (resultSet.next()) {
                tables.add(resultSet.getString("table_name"));
            }
        }
        assertEquals(List.of("subject_profile_assets", "subject_profiles", "voice_profiles"), tables);
    }

    @Test
    void voiceProfilesRejectAnUnknownStatus() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into voice_profiles (voice_profile_id, name, provider, model, status, created_at)
                     values (?, 'Narrator', 'openai', 'tts-1', 'CLONING', now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
        }
    }

    @Test
    void voiceProfilesRequireAKnownSampleAsset() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into voice_profiles (voice_profile_id, name, provider, model, sample_asset_id, status,
                                                created_at)
                     values (?, 'Narrator', 'openai', 'tts-1', ?, 'READY', now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, UUID.randomUUID());
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23503", exception.getSQLState());
        }
    }

    @Test
    void subjectProfilesRejectDuplicateReferenceAssets() throws SQLException {
        UUID subjectProfileId = UUID.randomUUID();
        UUID assetId = assetId();
        try (Connection connection = open()) {
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into subject_profiles (subject_profile_id, name, created_at)
                    values (?, 'Hero', now())
                    """)) {
                insert.setObject(1, subjectProfileId);
                assertEquals(1, insert.executeUpdate());
            }
            insertSubjectAsset(connection, subjectProfileId, assetId, 0);
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into subject_profile_assets (subject_profile_id, asset_id, position)
                    values (?, ?, 1)
                    """)) {
                insert.setObject(1, subjectProfileId);
                insert.setObject(2, assetId);
                SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
                assertEquals("23505", exception.getSQLState());
            }
        }
    }

    @Test
    void subjectReferencesCascadeFromTheirSubject() throws SQLException {
        UUID subjectProfileId = UUID.randomUUID();
        UUID assetId = assetId();
        try (Connection connection = open()) {
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into subject_profiles (subject_profile_id, name, created_at)
                    values (?, 'Hero', now())
                    """)) {
                insert.setObject(1, subjectProfileId);
                insert.executeUpdate();
            }
            insertSubjectAsset(connection, subjectProfileId, assetId, 0);
            try (PreparedStatement delete = connection.prepareStatement(
                    "delete from subject_profiles where subject_profile_id = ?")) {
                delete.setObject(1, subjectProfileId);
                assertEquals(1, delete.executeUpdate());
            }
            try (PreparedStatement count = connection.prepareStatement(
                    "select count(*) from subject_profile_assets where subject_profile_id = ?")) {
                count.setObject(1, subjectProfileId);
                try (ResultSet resultSet = count.executeQuery()) {
                    assertTrue(resultSet.next());
                    assertEquals(0, resultSet.getInt(1));
                }
            }
        }
    }

    @Test
    void migrationsCreateTheBillingLimitsTableWithItsConstraintsAndIndex() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select table_name from information_schema.tables
                     where table_schema = 'public' and table_name = 'billing_limits'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals("billing_limits", resultSet.getString("table_name"));
        }
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select count(*) from pg_constraint
                     where conname in ('chk_billing_limits_period', 'chk_billing_limits_amount',
                                       'uq_billing_limits_wallet_period', 'fk_billing_limits_wallet')
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(4, resultSet.getInt(1));
        }
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select count(*) from pg_indexes
                     where schemaname = 'public' and indexname = 'idx_billing_limits_wallet_id'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
    }

    @Test
    void billingLimitsRejectAnUnknownPeriod() throws SQLException {
        UUID walletId = walletId();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into billing_limits (limit_id, wallet_id, period, amount, created_at, updated_at)
                     values (?, ?, 'YEARLY', 10.00, now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, walletId);
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
            assertTrue(exception.getMessage().contains("chk_billing_limits_period"));
        }
    }

    @Test
    void billingLimitsRejectANonPositiveAmount() throws SQLException {
        UUID walletId = walletId();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into billing_limits (limit_id, wallet_id, period, amount, created_at, updated_at)
                     values (?, ?, 'DAILY', 0, now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, walletId);
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23514", exception.getSQLState());
            assertTrue(exception.getMessage().contains("chk_billing_limits_amount"));
        }
    }

    @Test
    void billingLimitsAreUniquePerWalletAndPeriod() throws SQLException {
        UUID walletId = walletId();
        insertBillingLimit(walletId, "DAILY");
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into billing_limits (limit_id, wallet_id, period, amount, created_at, updated_at)
                     values (?, ?, 'DAILY', 20.00, now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, walletId);
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23505", exception.getSQLState());
        }
    }

    @Test
    void billingLimitsRequireAKnownWallet() throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into billing_limits (limit_id, wallet_id, period, amount, created_at, updated_at)
                     values (?, ?, 'DAILY', 10.00, now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, UUID.randomUUID());
            SQLException exception = assertThrows(SQLException.class, insert::executeUpdate);
            assertEquals("23503", exception.getSQLState());
        }
    }

    @Test
    void migrationsAddTheCanvasListingIndex() throws SQLException {
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select count(*) from pg_indexes
                     where schemaname = 'public' and indexname = 'idx_canvases_created_at'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            assertEquals(1, resultSet.getInt(1));
        }
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select indexdef from pg_indexes
                     where schemaname = 'public' and indexname = 'idx_canvases_created_at'
                     """);
             ResultSet resultSet = query.executeQuery()) {
            assertTrue(resultSet.next());
            String definition = resultSet.getString("indexdef").toLowerCase(Locale.ROOT);
            assertTrue(definition.contains("on public.canvases"), definition);
            assertTrue(definition.contains("created_at desc, canvas_id desc"), definition);
        }
    }

    private static UUID walletId() throws SQLException {
        UUID walletId = UUID.randomUUID();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into wallets (wallet_id, currency, balance_minor, updated_at)
                     values (?, 'CNY', 100000, now())
                     """)) {
            insert.setObject(1, walletId);
            insert.executeUpdate();
        }
        return walletId;
    }

    private static void insertBillingLimit(UUID walletId, String period) throws SQLException {
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into billing_limits (limit_id, wallet_id, period, amount, created_at, updated_at)
                     values (?, ?, ?, 10.00, now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, walletId);
            insert.setString(3, period);
            insert.executeUpdate();
        }
    }

    private static UUID assetId() throws SQLException {
        UUID assetId = UUID.randomUUID();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into media_assets (asset_id, uri, mime_type, size_bytes, created_at)
                     values (?, ?, 'image/png', 10, now())
                     """)) {
            insert.setObject(1, assetId);
            insert.setString(2, "file:///assets/" + assetId);
            insert.executeUpdate();
        }
        return assetId;
    }

    private static void insertSubjectAsset(Connection connection, UUID subjectProfileId, UUID assetId, int position)
            throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                insert into subject_profile_assets (subject_profile_id, asset_id, position)
                values (?, ?, ?)
                """)) {
            insert.setObject(1, subjectProfileId);
            insert.setObject(2, assetId);
            insert.setInt(3, position);
            insert.executeUpdate();
        }
    }

    private static UUID canvasId(Connection connection) throws SQLException {
        UUID canvasId = UUID.randomUUID();
        try (PreparedStatement insert = connection.prepareStatement("""
                insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                values (?, 0, '[]'::jsonb, '[]'::jsonb, now(), now())
                """)) {
            insert.setObject(1, canvasId);
            insert.executeUpdate();
        }
        return canvasId;
    }

    private static void insertMediaVersion(Connection connection, UUID canvasId, UUID nodeId, int version)
            throws SQLException {
        try (PreparedStatement insert = connection.prepareStatement("""
                insert into canvas_node_media_versions (media_version_id, canvas_id, node_id, asset_id,
                                                       media_type, version, created_at)
                values (?, ?, ?, ?, 'image/png', ?, now())
                """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, canvasId);
            insert.setObject(3, nodeId);
            insert.setObject(4, UUID.randomUUID());
            insert.setInt(5, version);
            insert.executeUpdate();
        }
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
