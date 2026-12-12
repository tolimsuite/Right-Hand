package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.validation.Validate;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.canvas.Operation;
import com.fasterxml.jackson.core.JsonProcessingException;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.sql.SQLException;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Optional;
import java.util.UUID;

// Ported from zhush-boot4-ai-parent, agent_approval compare-and-set decision updates.
public final class JdbcApprovalRepository implements ApprovalRepository {

    private static final TypeReference<List<Operation>> OPERATIONS_TYPE = new TypeReference<>() {
    };

    private final JdbcClient jdbc;
    private final ObjectMapper mapper;

    public JdbcApprovalRepository(JdbcClient jdbc, ObjectMapper mapper) {
        this.jdbc = Validate.notNull(jdbc, "jdbc");
        this.mapper = Validate.notNull(mapper, "mapper");
    }

    @Override
    public void save(OperationApproval approval) {
        Validate.notNull(approval, "approval");
        try {
            jdbc.sql("""
                            insert into agent_approvals (approval_id, task_id, operations_hash, operations, status,
                                                         requested_at, decided_at, decided_by)
                            values (:approvalId, :taskId, :operationsHash, cast(:operations as jsonb), :status,
                                    :requestedAt, cast(:decidedAt as timestamptz), cast(:decidedBy as text))
                            """)
                    .param("approvalId", UUID.fromString(approval.approvalId().value()))
                    .param("taskId", UUID.fromString(approval.taskId().value()))
                    .param("operationsHash", approval.operationsHash())
                    .param("operations", writeOperations(approval.operations()))
                    .param("status", approval.status().name())
                    .param("requestedAt", approval.requestedAt().atOffset(ZoneOffset.UTC))
                    .param("decidedAt", offsetOrNull(approval.decidedAt()))
                    .param("decidedBy", approval.decidedBy())
                    .update();
        } catch (DuplicateKeyException duplicate) {
            throw new BizException(CommunalErrorCode.CONFLICT, duplicate, approval.taskId().value());
        }
    }

    @Override
    public Optional<OperationApproval> findById(Id approvalId) {
        Validate.notNull(approvalId, "approvalId");
        return jdbc.sql("""
                        select approval_id, task_id, operations_hash, operations, status, requested_at, decided_at,
                               decided_by
                        from agent_approvals
                        where approval_id = :approvalId
                        """)
                .param("approvalId", UUID.fromString(approvalId.value()))
                .query((resultSet, rowNumber) -> mapApproval(resultSet, mapper))
                .optional();
    }

    @Override
    public Optional<OperationApproval> findPendingByTask(Id taskId) {
        Validate.notNull(taskId, "taskId");
        return jdbc.sql("""
                        select approval_id, task_id, operations_hash, operations, status, requested_at, decided_at,
                               decided_by
                        from agent_approvals
                        where task_id = :taskId and status = 'PENDING'
                        order by requested_at desc
                        limit 1
                        """)
                .param("taskId", UUID.fromString(taskId.value()))
                .query((resultSet, rowNumber) -> mapApproval(resultSet, mapper))
                .optional();
    }

    @Override
    public PageResponse<OperationApproval> search(ApprovalSearchCriteria criteria, PageRequest page) {
        Validate.notNull(criteria, "criteria");
        Validate.notNull(page, "page");
        String filter = criteria.filtersByStatus() ? " where status = :status" : "";
        JdbcClient.StatementSpec count = jdbc.sql("select count(*) from agent_approvals" + filter);
        JdbcClient.StatementSpec rows = jdbc.sql("""
                        select approval_id, task_id, operations_hash, operations, status, requested_at, decided_at,
                               decided_by
                        from agent_approvals""" + filter
                        + " order by requested_at desc, approval_id desc limit :limit offset :offset");
        if (criteria.filtersByStatus()) {
            count = count.param("status", criteria.status().name());
            rows = rows.param("status", criteria.status().name());
        }
        long total = count.query(Long.class).single();
        List<OperationApproval> items = rows
                .param("limit", page.size())
                .param("offset", page.offset())
                .query((resultSet, rowNumber) -> mapApproval(resultSet, mapper))
                .list();
        return PageResponse.of(items, total, page);
    }

    @Override
    public int cancelPendingByTask(Id taskId) {
        Validate.notNull(taskId, "taskId");
        return jdbc.sql("""
                        update agent_approvals set status = 'CANCELLED', decided_at = now(), decided_by = :decidedBy
                        where task_id = :taskId and status = 'PENDING'
                        """)
                .param("decidedBy", OperationApproval.SYSTEM_DECIDER)
                .param("taskId", UUID.fromString(taskId.value()))
                .update();
    }

    @Override
    public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
        Validate.notNull(approvalId, "approvalId");
        Validate.isTrue(status != null && status != ApprovalStatus.PENDING && status != ApprovalStatus.CANCELLED,
                CommunalErrorCode.INVALID_ARGUMENT, "status");
        Validate.notBlank(decidedBy, "decidedBy");
        int updated = jdbc.sql("""
                        update agent_approvals set status = :status, decided_at = now(), decided_by = :decidedBy
                        where approval_id = :approvalId and status = 'PENDING'
                        """)
                .param("status", status.name())
                .param("decidedBy", decidedBy)
                .param("approvalId", UUID.fromString(approvalId.value()))
                .update();
        return updated == 1;
    }

    static OperationApproval mapApproval(ResultSet resultSet, ObjectMapper mapper) throws SQLException {
        return new OperationApproval(
                Id.of(resultSet.getString("approval_id")),
                Id.of(resultSet.getString("task_id")),
                trimHash(resultSet.getString("operations_hash")),
                readOperations(resultSet.getString("operations"), mapper),
                statusFromDatabase(resultSet.getString("status")),
                resultSet.getObject("requested_at", OffsetDateTime.class).toInstant(),
                toInstantOrNull(resultSet.getObject("decided_at", OffsetDateTime.class)),
                resultSet.getString("decided_by"));
    }

    static ApprovalStatus statusFromDatabase(String value) {
        if (value == null) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, "status");
        }
        try {
            return ApprovalStatus.valueOf(value);
        } catch (IllegalArgumentException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private String writeOperations(List<Operation> operations) {
        try {
            return mapper.writeValueAsString(operations);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static List<Operation> readOperations(String json, ObjectMapper mapper) {
        try {
            return mapper.readValue(json, OPERATIONS_TYPE);
        } catch (JsonProcessingException exception) {
            throw new BizException(CommunalErrorCode.INTERNAL_ERROR, exception);
        }
    }

    private static OffsetDateTime offsetOrNull(Instant instant) {
        return instant == null ? null : instant.atOffset(ZoneOffset.UTC);
    }

    private static Instant toInstantOrNull(OffsetDateTime offsetDateTime) {
        return offsetDateTime == null ? null : offsetDateTime.toInstant();
    }

    private static String trimHash(String operationsHash) {
        return operationsHash == null ? null : operationsHash.strip();
    }
}
