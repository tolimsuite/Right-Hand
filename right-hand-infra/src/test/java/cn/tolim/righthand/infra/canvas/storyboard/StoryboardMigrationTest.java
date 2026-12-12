package cn.tolim.righthand.infra.canvas.storyboard;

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

@Testcontainers(disabledWithoutDocker = true)
class StoryboardMigrationTest {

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
    void migrationsCreateTheStoryboardTimelineAndWorldTables() throws SQLException {
        List<String> tables = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement query = connection.prepareStatement("""
                     select table_name from information_schema.tables
                     where table_schema = 'public'
                       and table_name in ('storyboards', 'storyboard_scenes', 'storyboard_shots', 'world_scenes',
                                          'timeline_tracks', 'timeline_clips')
                     order by table_name
                     """);
             ResultSet resultSet = query.executeQuery()) {
            while (resultSet.next()) {
                tables.add(resultSet.getString("table_name"));
            }
        }
        assertEquals(List.of("storyboard_scenes", "storyboard_shots", "storyboards", "timeline_clips",
                "timeline_tracks", "world_scenes"), tables);
    }

    @Test
    void storyboardsRejectUnknownStatuses() throws SQLException {
        UUID canvasId = seedCanvas();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into storyboards (storyboard_id, canvas_id, title, status, created_at, updated_at)
                     values (?, ?, 'Board', 'paused', now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, canvasId);
            assertThrows(SQLException.class, insert::executeUpdate);
        }
    }

    @Test
    void deletingAStoryboardCascadesItsScenesAndShots() throws SQLException {
        UUID canvasId = seedCanvas();
        UUID storyboardId = UUID.randomUUID();
        UUID sceneId = UUID.randomUUID();
        try (Connection connection = open()) {
            execute(connection, "insert into storyboards (storyboard_id, canvas_id, title, status, created_at,"
                    + " updated_at) values (?, ?, 'Board', 'draft', now(), now())", storyboardId, canvasId);
            execute(connection, "insert into storyboard_scenes (scene_id, storyboard_id, ordinal, title, shot_json,"
                    + " created_at, updated_at) values (?, ?, 0, 'Scene', '{}'::jsonb, now(), now())", sceneId,
                    storyboardId);
            execute(connection, "insert into storyboard_shots (shot_id, scene_id, ordinal, prompt, duration_ms,"
                    + " status, created_at, updated_at) values (?, ?, 0, 'prompt', 1000, 'draft', now(), now())",
                    UUID.randomUUID(), sceneId);

            execute(connection, "delete from storyboards where storyboard_id = ?", storyboardId);

            assertEquals(0, count(connection, "select count(*) from storyboard_scenes where storyboard_id = ?",
                    storyboardId));
            assertEquals(0, count(connection, "select count(*) from storyboard_shots where scene_id = ?", sceneId));
        }
    }

    @Test
    void worldScenesKeepOnlyCanvasAndStoryboardReferencesThatExist() throws SQLException {
        UUID canvasId = seedCanvas();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into world_scenes (world_scene_id, canvas_id, name, scene_json, storyboard_scene_id,
                                               created_at, updated_at)
                     values (?, ?, 'Rooftop', '{}'::jsonb, ?, now(), now())
                     """)) {
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, canvasId);
            insert.setObject(3, UUID.randomUUID());
            assertThrows(SQLException.class, insert::executeUpdate);
        }
    }

    @Test
    void timelineClipsRejectEmptySpans() throws SQLException {
        UUID canvasId = seedCanvas();
        UUID trackId = UUID.randomUUID();
        try (Connection connection = open()) {
            execute(connection, "insert into timeline_tracks (track_id, canvas_id, track_type, ordinal, created_at,"
                    + " updated_at) values (?, ?, 'video', 0, now(), now())", trackId, canvasId);
            try (PreparedStatement insert = connection.prepareStatement("""
                    insert into timeline_clips (clip_id, track_id, start_ms, end_ms, offset_ms, created_at, updated_at)
                    values (?, ?, 1000, 1000, 0, now(), now())
                    """)) {
                insert.setObject(1, UUID.randomUUID());
                insert.setObject(2, trackId);
                assertThrows(SQLException.class, insert::executeUpdate);
            }
        }
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }

    private static UUID seedCanvas() throws SQLException {
        UUID canvasId = UUID.randomUUID();
        try (Connection connection = open()) {
            execute(connection, "insert into canvases (canvas_id, version, created_at, updated_at)"
                    + " values (?, 0, now(), now())", canvasId);
        }
        return canvasId;
    }

    private static void execute(Connection connection, String sql, Object... parameters) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            for (int index = 0; index < parameters.length; index++) {
                statement.setObject(index + 1, parameters[index]);
            }
            statement.executeUpdate();
        }
    }

    private static long count(Connection connection, String sql, Object parameter) throws SQLException {
        try (PreparedStatement statement = connection.prepareStatement(sql)) {
            statement.setObject(1, parameter);
            try (ResultSet resultSet = statement.executeQuery()) {
                resultSet.next();
                return resultSet.getLong(1);
            }
        }
    }
}
