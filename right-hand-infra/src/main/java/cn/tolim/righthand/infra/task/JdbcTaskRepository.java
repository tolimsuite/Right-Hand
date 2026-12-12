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
import cn.tolim.righthand.domain.task.TaskSearchCriteria;
import cn.tolim.righthand.domain.task.TaskStatusSummary;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.Collection;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;
import java.util.regex.Pattern;

public final class JdbcTaskRepository implements TaskRepository {

    private static final TypeReference<Map<String, Object>> OPTIONS_TYPE = new TypeReference<>() {
    };
    private static final Pattern SHA_256_HEX = Pattern.compile("^[a-f0-9]{64}$");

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
    public List<Task> findActiveByCanvases(Collection<Id> canvasIds) {
        Validate.notNull(canvasIds, "canvasIds");
        // PENDING, RUNNING and RETRYING are the non-terminal states of the frozen task state machine.
        return jdbc.sql("""
                        select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,
                               failure_code, failure_message, checkpoint, attempt_count, created_at
                        from tasks
                        where canvas_id in (:canvasIds) and status in ('PENDING', 'RUNNING', 'RETRYING')
                        order by created_at
                        """)
                .param("canvasIds", canvasIds.stream().map(canvasId -> UUID.fromString(canvasId.value())).toList())
                .query((resultSet, rowNumber) -> mapTask(resultSet, mapper))
                .list();
    }

    @Override
    public PageResponse<Task> search(TaskSearchCriteria criteria, PageRequest page) {
        Validate.notNull(criteria, "criteria");
        Validate.notNull(page, "page");
        String filter = searchFilter(criteria);
        JdbcClient.StatementSpec count = bindSearchFilter(
                jdbc.sql("select count(*) from tasks where " + filter), criteria);
        JdbcClient.StatementSpec rows = bindSearchFilter(jdbc.sql(
                        "select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,"
                                + " failure_code, failure_message, checkpoint, attempt_count, created_at"
                                + " from tasks where " + filter
                                + " order by created_at desc limit :limit offset :offset"), criteria)
                .param("limit", page.size())
                .param("offset", page.offset());
        long total = count.query(Long.class).single();
        List<Task> items = rows.query((resultSet, rowNumber) -> mapTask(resultSet, mapper)).list();
        return PageResponse.of(items, total, page);
    }

    @Override
    public TaskStatusSummary summarize(Id canvasId) {
        JdbcClient.StatementSpec statement = jdbc.sql("""
                        select count(*) as total,
                               count(*) filter (where status = 'PENDING') as pending,
                               count(*) filter (where status = 'RUNNING') as running,
                               count(*) filter (where status = 'RETRYING') as retrying,
                               count(*) filter (where status = 'SUCCEEDED') as succeeded,
                               count(*) filter (where status = 'FAILED') as failed,
                               count(*) filter (where status = 'CANCELLED') as cancelled
                        from tasks""" + (canvasId == null ? "" : " where canvas_id = :canvasId"));
        if (canvasId != null) {
            statement = statement.param("canvasId", UUID.fromString(canvasId.value()));
        }
        return statement.query((resultSet, rowNumber) -> mapSummary(resultSet)).single();
    }

    private static String searchFilter(TaskSearchCriteria criteria) {
        StringBuilder filter = new StringBuilder("canvas_id = :canvasId");
        if (!criteria.statuses().isEmpty()) {
            filter.append(" and status in (:statuses)");
        }
        if (criteria.providerId() != null) {
            filter.append(" and provider_id = :providerId");
        }
        if (criteria.modelId() != null) {
            filter.append(" and model_id = :modelId");
        }
        return filter.toString();
    }

    private static JdbcClient.StatementSpec bindSearchFilter(JdbcClient.StatementSpec statement,
                                                             TaskSearchCriteria criteria) {
        JdbcClient.StatementSpec bound = statement.param("canvasId", UUID.fromString(criteria.canvasId().value()));
        if (!criteria.statuses().isEmpty()) {
            bound = bound.param("statuses", criteria.statuses().stream().map(TaskStatus::code).sorted().toList());
        }
        if (criteria.providerId() != null) {
            bound = bound.param("providerId", criteria.providerId());
        }
        if (criteria.modelId() != null) {
            bound = bound.param("modelId", criteria.modelId());
        }
        return bound;
    }

    @Override
    public Optional<Task> findActiveByRequestHash(Id canvasId, String requestHash) {
        Validate.notNull(canvasId, "canvasId");
        Validate.matches(requestHash, "requestHash", SHA_256_HEX);
        return jdbc.sql("""
                        select task_id, canvas_id, canvas_version, prompt, provider_id, model_id, options, status,
                               failure_code, failure_message, checkpoint, attempt_count, created_at
                        from tasks
                        where canvas_id = :canvasId and request_hash = :requestHash
                          and status in ('PENDING', 'RUNNING', 'RETRYING')
                        order by created_at
                        limit 1
                        """)
                .param("canvasId", UUID.fromString(canvasId.value()))
                .param("requestHash", requestHash)
                .query((resultSet, rowNumber) -> mapTask(resultSet, mapper))
                .optional();
    }

    @Override
    public void recordRequestHash(Id taskId, String requestHash) {
        Validate.notNull(taskId, "taskId");
        Validate.matches(requestHash, "requestHash", SHA_256_HEX);
        jdbc.sql("update tasks set request_hash = :requestHash, updated_at = now() where task_id = :taskId")
                .param("requestHash", requestHash)
                .param("taskId", UUID.fromString(taskId.value()))
                .update();
    }

    @Override
    public boolean cancelIfActive(Id taskId) {
        Validate.notNull(taskId, "taskId");
        // PENDING, RUNNING and RETRYING are the non-terminal states of the frozen task state machine.
        int updated = jdbc.sql("""
                        update tasks set status = 'CANCELLED', updated_at = now()
                        where task_id = :taskId and status in ('PENDING', 'RUNNING', 'RETRYING')
                        """)
                .param("taskId", UUID.fromString(taskId.value()))
                .update();
        return updated > 0;
    }

    @Override
    public boolean completeIfRunning(Task task) {
        Validate.notNull(task, "task");
        TaskFailure failure = task.failure();
        int updated = jdbc.sql("""
                        update tasks
                        set status = :status, failure_code = :failureCode, failure_message = :failureMessage,
                            checkpoint = cast(:checkpoint as jsonb), attempt_count = :attemptCount, updated_at = now()
                        where task_id = :taskId and status = 'RUNNING'
                        """)
                .param("taskId", UUID.fromString(task.taskId().value()))
                .param("status", task.status().code())
                .param("failureCode", failure == null ? null : failure.code())
                .param("failureMessage", failure == null ? null : failure.message())
                .param("checkpoint", writeCheckpoint(task.checkpoint()))
                .param("attemptCount", task.attemptCount())
                .update();
        return updated > 0;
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

    static TaskStatusSummary mapSummary(ResultSet resultSet) throws SQLException {
        return new TaskStatusSummary(
                resultSet.getLong("pending"),
                resultSet.getLong("running"),
                resultSet.getLong("retrying"),
                resultSet.getLong("succeeded"),
                resultSet.getLong("failed"),
                resultSet.getLong("cancelled"),
                resultSet.getLong("total"));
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
