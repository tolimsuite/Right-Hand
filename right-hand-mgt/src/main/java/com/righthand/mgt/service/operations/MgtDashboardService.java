package com.righthand.mgt.service.operations;

import java.lang.management.ManagementFactory;
import java.sql.Connection;
import java.sql.DatabaseMetaData;
import java.time.Clock;
import java.time.Instant;
import java.util.Locale;
import javax.sql.DataSource;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;

@Service
public class MgtDashboardService {
    private final JdbcTemplate jdbcTemplate;
    private final DataSource dataSource;
    private final Clock clock;

    public MgtDashboardService(JdbcTemplate jdbcTemplate, DataSource dataSource, Clock clock) {
        this.jdbcTemplate = jdbcTemplate;
        this.dataSource = dataSource;
        this.clock = clock;
    }

    public DashboardView overview() {
        return new DashboardView(
                count("rh_identity_user"),
                count("rh_project"),
                count("rh_canvas_workspace"),
                count("rh_asset"),
                count("rh_image_generation_task"),
                count("rh_assistant_session"),
                count("rh_studio_work"),
                count("rh_skill"),
                count("rh_notification"),
                clock.instant());
    }

    public OpsHealthView health() {
        DatabaseInfo databaseInfo = databaseInfo();
        Runtime runtime = Runtime.getRuntime();
        long used = runtime.totalMemory() - runtime.freeMemory();
        return new OpsHealthView(
                true,
                databaseInfo.product(),
                databaseInfo.version(),
                clock.instant(),
                ManagementFactory.getRuntimeMXBean().getUptime(),
                System.getProperty("java.version"),
                runtime.availableProcessors(),
                used,
                runtime.totalMemory(),
                runtime.maxMemory());
    }

    private long count(String table) {
        Long value = jdbcTemplate.queryForObject("select count(*) from " + table, Long.class);
        return value == null ? 0L : value;
    }

    private DatabaseInfo databaseInfo() {
        try (Connection connection = dataSource.getConnection()) {
            DatabaseMetaData metadata = connection.getMetaData();
            return new DatabaseInfo(metadata.getDatabaseProductName(), metadata.getDatabaseProductVersion());
        } catch (Exception exception) {
            throw new IllegalStateException("Database metadata lookup failed", exception);
        }
    }

    public record DashboardView(
            long users, long projects, long workspaces, long assets, long imageGenerationTasks,
            long assistantSessions, long studioWorks, long skills, long notifications, Instant generatedAt) {
    }

    public record OpsHealthView(
            boolean healthy, String databaseProduct, String databaseVersion, Instant serverTime,
            long uptimeMillis, String javaVersion, int availableProcessors,
            long usedMemoryBytes, long totalMemoryBytes, long maxMemoryBytes) {
    }

    private record DatabaseInfo(String product, String version) {
    }
}
