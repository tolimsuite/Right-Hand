package cn.tolim.righthand.infra.task;

import cn.tolim.righthand.communal.dictionary.TaskStatus;
import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.task.Task;
import cn.tolim.righthand.domain.task.TaskCheckpoint;
import cn.tolim.righthand.domain.task.TaskFailure;
import cn.tolim.righthand.domain.task.TaskRepository;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.Set;
import java.util.UUID;

public final class JdbcTaskRepository implements TaskRepository {

    private static final TypeReference<Map<String, Object>> OPTIONS_TYPE = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public JdbcTaskRepository(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    @Override
    public Optional<Task> findById(Id taskId) {
        Validate.notNull(taskId, "taskId");
        return jdbc.sql("""
                        select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,
                               failure_code, failure_message, checkpoint, attempt_count, created_at
                        from tasks where task_id = :taskId
                        """)
                .param("taskId", UUID.fromString(taskId.value()))
                .query((resultSet, rowNumber) -> mapTask(resultSet, mapper))
                .optional();
    }

    @Override
    public List<Task> findActiveByCanvas(Id canvasId) {
        Validate.notNull(canvasId, "canvasId");
        // PENDING, RUNNING and RETRYING are the non-terminal states of the frozen task state machine.
        return jdbc.sql("""
                        select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,
                               failure_code, failure_message, checkpoint, attempt_count, created_at
                        from tasks
                        where canvas_id = :canvasId and status in ('PENDING', 'RUNNING', 'RETRYING')
                        order by created_at
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .query((resultSet, rowNumber) -> mapTask(resultSet, mapper))
                .list();
    }

    @Override
    public PageResponse<Task> search(Id canvasId, Set<TaskStatus> statuses, PageRequest page) {
        Validate.notNull(canvasId, "canvasId");
        Validate.notNull(statuses, "statuses");
        Validate.notNull(page, "page");
        String statusFilter = statuses.isEmpty() ? "" : " and status in (:statuses)";
        JdbcClient.StatementSpec count = jdbc.sql(
                        "select count(*) from tasks where canvas_id = :canvasId" + statusFilter)
                .param("canvasId", UUID.fromString(canvasId.value()));
        JdbcClient.StatementSpec rows = jdbc.sql("""
                        select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,
                               failure_code, failure_message, checkpoint, attempt_count, created_at
                        from tasks
                        where canvas_id = :canvasId""" + statusFilter + """
                        order by created_at desc
                        limit :limit offset :offset
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("limit", page.size())
                .param("offset", page.offset());
        if (!statuses.isEmpty()) {
            List<String> codes = statuses.stream().map(TaskStatus::code).sorted().toList();
            count = count.param("statuses", codes);
            rows = rows.param("statuses", codes);
        }
        long total = count.query(Long.class).single();
        List<Task> items = rows.query((resultSet, rowNumber) -> mapTask(resultSet, mapper)).list();
        return PageResponse.of(items, total, page);
    }

    @Override
    public void save(Task task) {
        Validate.notNull(task, "task");
        TaskFailure failure = task.failure();
        jdbc.sql("""
                        insert into tasks (task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options,
                                           status, failure_code, failure_message, checkpoint, attempt_count,
                                           created_at, updated_at)
                        values (:taskId, :canvasId, :canvasVersion, :prompt, :providerId, :modelId,
                                cast(:options as jsonb), :status, :failureCode, :failureMessage,
                                cast(:checkpoint as jsonb), :attemptCount, :createdAt, now())
                        on conflict (task_id) do update
                        set canvas_id = excluded.canvas_id,
                            canvas_version = excluded.canvas_version,
                            prompt = excluded.prompt,
                            provider_id = excluded.provider_id,
                            model_id = excluded.model_id,
                            options = excluded.options,
                            status = excluded.status,
                            failure_code = excluded.failure_code,
                            failure_message = excluded.failure_message,
                            checkpoint = excluded.checkpoint,
                            attempt_count = excluded.attempt_count,
                            updated_at = now()
                        """)
                .param("taskId", UUID.fromString(task.taskId().value()))
                .param("canvasId", UUID.fromString(task.canvasId().value()))
                .param("canvasVersion", task.canvasVersion())
                .param("prompt", task.prompt())
                .param("providerId", task.providerId())
                .param("modelId", task.modelId())
                .param("options", writeOptions(task.options()))
                .param("status", task.status().code())
                .param("failureCode", failure == null ? null : failure.code())
                .param("failureMessage", failure == null ? null : failure.message())
                .param("checkpoint", writeCheckpoint(task.checkpoint()))
                .param("attemptCount", task.attemptCount())
                .param("createdAt", task.createdAt().atOffset(ZoneOffset.UTC))
                .update();
    }

    static Task mapTask(ResultSet resultSet, ObjectMapper mapper) throws SQLException {
        TaskStatus status = TaskStatus.fromCode(resultSet.getString("status"));
        TaskFailure failure = status == TaskStatus.FAILED
                ? new TaskFailure(resultSet.getString("failure_code"), resultSet.getString("failure_message"))
                : null;
        return new Task(
                Id.of(resultSet.getString("task_id")),
                Id.of(resultSet.getString("canvas_id")),
                resultSet.getLong("canvas_version"),
                resultSet.getString("prompt"),
                resultSet.getString("provider_id"),
                resultSet.getString("model_id"),
                readOptions(resultSet.getString("options"), mapper),
                status,
                failure,
                readCheckpoint(resultSet.getString("checkpoint"), mapper),
                resultSet.getInt("attempt_count"),
                resultSet.getObject("created_at", OffsetDateTime.class).toInstant());
    }

    private String writeOptions(Map<String, Object> options) {
        try {
            return mapper.writeValueAsString(options);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private String writeCheckpoint(TaskCheckpoint checkpoint) {
        if (checkpoint == null) {
            return null;
        }
        try {
            return mapper.writeValueAsString(checkpoint);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static Map<String, Object> readOptions(String json, ObjectMapper mapper) {
        try {
            return mapper.readValue(json, OPTIONS_TYPE);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static TaskCheckpoint readCheckpoint(String json, ObjectMapper mapper) {
        if (json == null) {
            return null;
        }
        try {
            return mapper.readValue(json, TaskCheckpoint.class);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }
}
