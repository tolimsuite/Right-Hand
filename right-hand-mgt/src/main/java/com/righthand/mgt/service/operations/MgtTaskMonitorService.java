package com.righthand.mgt.service.operations;

import com.righthand.communal.page.PageResult;
import com.righthand.mgt.service.MgtPaging;
import java.sql.ResultSet;
import java.sql.SQLException;
import java.sql.Timestamp;
import java.time.Instant;
import java.util.ArrayList;
import java.util.List;
import java.util.Locale;
import org.springframework.jdbc.core.JdbcTemplate;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;
import org.springframework.util.StringUtils;

@Service
public class MgtTaskMonitorService {
    private final JdbcTemplate jdbcTemplate;

    public MgtTaskMonitorService(JdbcTemplate jdbcTemplate) {
        this.jdbcTemplate = jdbcTemplate;
    }

    @Transactional(readOnly = true)
    public TaskSummary summary() {
        return new TaskSummary(
                statusCounts("rh_image_generation_task"),
                statusCounts("rh_studio_generation_job"));
    }

    @Transactional(readOnly = true)
    public PageResult<ImageTaskView> listImageTasks(String status, int page, int size) {
        var pageable = MgtPaging.validate(page, size);
        List<Object> args = new ArrayList<>();
        String where = "";
        if (StringUtils.hasText(status)) {
            where = " where status = ?";
            args.add(normalizeStatus(status));
        }
        Long total = jdbcTemplate.queryForObject(
                "select count(*) from rh_image_generation_task" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageable.getPageSize());
        pageArgs.add(pageable.getOffset());
        List<ImageTaskView> rows = jdbcTemplate.query(
                "select id, owner_user_id, status, billing_status, model_code, error_code, error_message, "
                        + "attempt_count, created_at, updated_at from rh_image_generation_task"
                        + where + " order by id desc limit ? offset ?",
                (rs, rowNum) -> mapImageTask(rs), pageArgs.toArray());
        return new PageResult<>(rows, page, size, total == null ? 0L : total);
    }

    @Transactional(readOnly = true)
    public PageResult<StudioTaskView> listStudioJobs(String status, int page, int size) {
        var pageable = MgtPaging.validate(page, size);
        List<Object> args = new ArrayList<>();
        String where = "";
        if (StringUtils.hasText(status)) {
            where = " where status = ?";
            args.add(normalizeStatus(status));
        }
        Long total = jdbcTemplate.queryForObject(
                "select count(*) from rh_studio_generation_job" + where, Long.class, args.toArray());
        List<Object> pageArgs = new ArrayList<>(args);
        pageArgs.add(pageable.getPageSize());
        pageArgs.add(pageable.getOffset());
        List<StudioTaskView> rows = jdbcTemplate.query(
                "select id, episode_id, owner_user_id, stage, artifact_type, model_code, status, billing_status, "
                        + "error_code, created_at, updated_at, completed_at from rh_studio_generation_job"
                        + where + " order by id desc limit ? offset ?",
                (rs, rowNum) -> mapStudioJob(rs), pageArgs.toArray());
        return new PageResult<>(rows, page, size, total == null ? 0L : total);
    }

    private java.util.Map<String, Long> statusCounts(String table) {
        java.util.Map<String, Long> counts = new java.util.LinkedHashMap<>();
        jdbcTemplate.query("select status, count(*) as total from " + table + " group by status",
                rs -> {
                    counts.put(rs.getString("status"), rs.getLong("total"));
                });
        return java.util.Map.copyOf(counts);
    }

    private static String normalizeStatus(String status) {
        return status.trim().toUpperCase(Locale.ROOT);
    }

    private static ImageTaskView mapImageTask(ResultSet rs) throws SQLException {
        return new ImageTaskView(
                rs.getLong("id"), rs.getLong("owner_user_id"), rs.getString("status"),
                rs.getString("billing_status"), rs.getString("model_code"), rs.getString("error_code"),
                rs.getString("error_message"), rs.getInt("attempt_count"),
                instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at")));
    }

    private static StudioTaskView mapStudioJob(ResultSet rs) throws SQLException {
        return new StudioTaskView(
                rs.getLong("id"), rs.getLong("episode_id"), rs.getLong("owner_user_id"),
                rs.getString("stage"), rs.getString("artifact_type"), rs.getString("model_code"),
                rs.getString("status"), rs.getString("billing_status"), rs.getString("error_code"),
                instant(rs.getTimestamp("created_at")), instant(rs.getTimestamp("updated_at")),
                instant(rs.getTimestamp("completed_at")));
    }

    private static Instant instant(Timestamp value) {
        return value == null ? null : value.toInstant();
    }

    public record TaskSummary(java.util.Map<String, Long> imageGenerationTasks,
                              java.util.Map<String, Long> studioGenerationJobs) {
    }

    public record ImageTaskView(
            long id, long ownerUserId, String status, String billingStatus, String modelCode,
            String errorCode, String errorMessage, int attemptCount, Instant createdAt, Instant updatedAt) {
    }

    public record StudioTaskView(
            long id, long episodeId, long ownerUserId, String stage, String artifactType, String modelCode,
            String status, String billingStatus, String errorCode, Instant createdAt, Instant updatedAt,
            Instant completedAt) {
    }
}
