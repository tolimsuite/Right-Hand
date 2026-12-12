package cn.tolim.righthand.infra.it;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.canvas.Canvas;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.usage.DailyTaskCount;
import cn.tolim.righthand.infra.canvas.CanvasCodec;
import cn.tolim.righthand.infra.canvas.JdbcCanvasRepository;
import cn.tolim.righthand.infra.task.JdbcTaskRepository;
import cn.tolim.righthand.infra.usage.JdbcUsageQuery;
import com.fasterxml.jackson.databind.ObjectMapper;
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
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Statement;
import java.time.Instant;
import java.time.LocalDate;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.ArrayList;
import java.util.List;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertTrue;

@Testcontainers(disabledWithoutDocker = true)
class QueryIndexesPostgresTest {

    private static final Instant WINDOW_FROM = Instant.parse("2026-12-02T00:00:00Z");
    private static final Instant WINDOW_TO = Instant.parse("2026-12-03T00:00:00Z");
    private static final int WINDOW_TASKS = 120;

    @Container
    static final PostgreSQLContainer POSTGRES = new PostgreSQLContainer("postgres:16-alpine");

    private static JdbcClient jdbc;
    private static JdbcTaskRepository taskRepository;
    private static JdbcCanvasRepository canvasRepository;
    private static JdbcUsageQuery usageQuery;
    private static UUID activeTaskCanvasId;
    private static UUID idleCanvasId;

    @BeforeAll
    static void migrateSeedAndAnalyze() throws SQLException {
        Flyway.configure()
                .dataSource(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword())
                .locations("classpath:db/migration")
                .load()
                .migrate();
        jdbc = JdbcClient.create(new DriverManagerDataSource(
                POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword()));
        ObjectMapper mapper = new ObjectMapper();
        taskRepository = new JdbcTaskRepository(jdbc, mapper);
        canvasRepository = new JdbcCanvasRepository(jdbc, new CanvasCodec(mapper));
        usageQuery = new JdbcUsageQuery(jdbc);
        activeTaskCanvasId = UUID.randomUUID();
        idleCanvasId = UUID.randomUUID();
        insertCanvases();
        insertTasks();
        analyze("canvases");
        analyze("tasks");
    }

    @Test
    void usageWindowAggregationUsesTheTaskCreatedAtIndex() throws SQLException {
        String plan = explain("select count(*) from tasks where created_at >= ? and created_at < ?",
                offset(WINDOW_FROM), offset(WINDOW_TO));

        assertTrue(plan.contains("idx_tasks_created_at"), plan);
        assertEquals(List.of(new DailyTaskCount(LocalDate.parse("2026-12-02"), WINDOW_TASKS, 70, 0, 10, 10, 0)),
                usageQuery.dailyTaskCounts(WINDOW_FROM, WINDOW_TO));
    }

    @Test
    void activeTaskLookupUsesTheCanvasIndexAndReturnsOnlyActiveTasks() throws SQLException {
        String plan = explain("""
                select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,
                       failure_code, failure_message, checkpoint, attempt_count, created_at
                from tasks
                where canvas_id = ? and status in ('PENDING', 'RUNNING', 'RETRYING')
                order by created_at
                """, activeTaskCanvasId);

        assertTrue(plan.contains("idx_tasks_canvas_id"), plan);
        List<Task> active = taskRepository.findActiveByCanvas(Id.of(activeTaskCanvasId.toString()));
        assertEquals(1, active.size());
        assertEquals(TaskStatus.RUNNING, active.getFirst().status());
        assertEquals(List.of(), taskRepository.findActiveByCanvas(Id.of(idleCanvasId.toString())));
    }

    @Test
    void canvasPagingUsesTheCreatedAtIndexAndReturnsNewestFirst() throws SQLException {
        String plan = explain("""
                select canvas_id, version, nodes, edges from canvases
                order by created_at desc, canvas_id desc
                limit ? offset ?
                """, 20, 0);

        assertTrue(plan.contains("idx_canvases_created_at"), plan);
        List<String> expected = new ArrayList<>();
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement("""
                     select canvas_id from canvases
                     order by created_at desc, canvas_id desc
                     limit 20 offset 0
                     """);
             ResultSet resultSet = statement.executeQuery()) {
            while (resultSet.next()) {
                expected.add(resultSet.getObject("canvas_id", UUID.class).toString());
            }
        }
        List<String> actual = canvasRepository.findAll(20, 0).stream().map(Canvas::id).map(Id::value).toList();
        assertEquals(expected, actual);
    }

    private static void insertCanvases() throws SQLException {
        try (Connection connection = open();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                    select gen_random_uuid(), 0, '[]'::jsonb, '[]'::jsonb,
                           timestamptz '2026-08-01 00:00:00+00' + generated.row_index * interval '1 hour',
                           timestamptz '2026-08-01 00:00:00+00' + generated.row_index * interval '1 hour'
                    from generate_series(1, 10000) as generated(row_index)
                    """);
        }
        for (UUID canvasId : List.of(activeTaskCanvasId, idleCanvasId)) {
            try (Connection connection = open();
                 PreparedStatement insert = connection.prepareStatement("""
                         insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                         values (?, 0, '[]'::jsonb, '[]'::jsonb, ?, ?)
                         """)) {
                OffsetDateTime createdAt = offset(Instant.parse("2026-08-20T00:00:00Z"));
                insert.setObject(1, canvasId);
                insert.setObject(2, createdAt);
                insert.setObject(3, createdAt);
                assertEquals(1, insert.executeUpdate());
            }
        }
    }

    private static void insertTasks() throws SQLException {
        UUID bulkCanvasId = canvasesRow();
        try (Connection connection = open();
             Statement statement = connection.createStatement()) {
            statement.execute("""
                    insert into tasks (task_id, canvas_id, canvas_version, prompt, options, status, created_at,
                                       updated_at)
                    select gen_random_uuid(), '%s'::uuid, 0, 'prompt', '{}'::jsonb, 'SUCCEEDED',
                           timestamptz '2026-09-01 00:00:00+00' + generated.row_index * interval '1 minute',
                           timestamptz '2026-09-01 00:00:00+00' + generated.row_index * interval '1 minute'
                    from generate_series(1, 9000) as generated(row_index)
                    """.formatted(bulkCanvasId));
            statement.execute("""
                    insert into tasks (task_id, canvas_id, canvas_version, prompt, options, status, created_at,
                                       updated_at)
                    select gen_random_uuid(), '%s'::uuid, 0, 'prompt', '{}'::jsonb,
                           case when generated.row_index <= 70 then 'SUCCEEDED'
                                when generated.row_index <= 100 then 'RUNNING'
                                when generated.row_index <= 110 then 'CANCELLED'
                                else 'RETRYING' end,
                           timestamptz '2026-12-02 00:00:00+00' + generated.row_index * interval '10 minutes',
                           timestamptz '2026-12-02 00:00:00+00' + generated.row_index * interval '10 minutes'
                    from generate_series(1, 120) as generated(row_index)
                    """.formatted(bulkCanvasId));
        }
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into tasks (task_id, canvas_id, canvas_version, prompt, options, status, created_at,
                                        updated_at)
                     values (?, ?, 0, 'prompt', '{}'::jsonb, 'RUNNING', ?, ?)
                     """)) {
            OffsetDateTime createdAt = offset(Instant.parse("2026-11-15T00:00:00Z"));
            insert.setObject(1, UUID.randomUUID());
            insert.setObject(2, activeTaskCanvasId);
            insert.setObject(3, createdAt);
            insert.setObject(4, createdAt);
            assertEquals(1, insert.executeUpdate());
        }
    }

    private static UUID canvasesRow() throws SQLException {
        UUID canvasId = UUID.randomUUID();
        try (Connection connection = open();
             PreparedStatement insert = connection.prepareStatement("""
                     insert into canvases (canvas_id, version, nodes, edges, created_at, updated_at)
                     values (?, 0, '[]'::jsonb, '[]'::jsonb, now(), now())
                     """)) {
            insert.setObject(1, canvasId);
            assertEquals(1, insert.executeUpdate());
        }
        return canvasId;
    }

    private static void analyze(String table) throws SQLException {
        try (Connection connection = open();
             Statement statement = connection.createStatement()) {
            statement.execute("vacuum analyze " + table);
        }
    }

    private static String explain(String sql, Object... parameters) throws SQLException {
        try (Connection connection = open();
             PreparedStatement statement = connection.prepareStatement("explain " + sql)) {
            for (int position = 0; position < parameters.length; position++) {
                statement.setObject(position + 1, parameters[position]);
            }
            StringBuilder plan = new StringBuilder();
            try (ResultSet resultSet = statement.executeQuery()) {
                while (resultSet.next()) {
                    plan.append(resultSet.getString(1)).append('\n');
                }
            }
            return plan.toString();
        }
    }

    private static OffsetDateTime offset(Instant instant) {
        return instant.atOffset(ZoneOffset.UTC);
    }

    private static Connection open() throws SQLException {
        return DriverManager.getConnection(POSTGRES.getJdbcUrl(), POSTGRES.getUsername(), POSTGRES.getPassword());
    }
}
