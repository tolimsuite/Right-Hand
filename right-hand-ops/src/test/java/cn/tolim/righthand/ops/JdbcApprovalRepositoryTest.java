package cn.tolim.righthand.ops;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;
import cn.tolim.righthand.communal.web.MutationId;
import cn.tolim.righthand.domain.approval.ApprovalSearchCriteria;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.domain.canvas.FieldPrecondition;
import cn.tolim.righthand.domain.canvas.Operation;
import cn.tolim.righthand.domain.canvas.OperationPreconditions;
import cn.tolim.righthand.domain.canvas.OperationTarget;
import com.fasterxml.jackson.core.type.TypeReference;
import com.fasterxml.jackson.databind.ObjectMapper;
import org.junit.jupiter.api.BeforeEach;
import org.junit.jupiter.api.Test;
import org.mockito.ArgumentCaptor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.jdbc.core.RowMapper;
import org.springframework.jdbc.core.simple.JdbcClient;

import java.sql.ResultSet;
import java.time.Instant;
import java.time.OffsetDateTime;
import java.time.ZoneOffset;
import java.util.List;
import java.util.Map;
import java.util.Optional;
import java.util.UUID;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertFalse;
import static org.junit.jupiter.api.Assertions.assertNull;
import static org.junit.jupiter.api.Assertions.assertThrows;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.mockito.ArgumentMatchers.any;
import static org.mockito.ArgumentMatchers.anyString;
import static org.mockito.ArgumentMatchers.eq;
import static org.mockito.ArgumentMatchers.isNull;
import static org.mockito.Mockito.doReturn;
import static org.mockito.Mockito.mock;
import static org.mockito.Mockito.never;
import static org.mockito.Mockito.times;
import static org.mockito.Mockito.verify;
import static org.mockito.Mockito.verifyNoInteractions;
import static org.mockito.Mockito.when;

class JdbcApprovalRepositoryTest {

    private static final String HASH = "c".repeat(64);
    private static final Instant REQUESTED_AT = Instant.parse("2026-12-12T00:00:00Z");
    private static final Instant DECIDED_AT = Instant.parse("2026-12-12T01:00:00Z");
    private static final ObjectMapper MAPPER = new ObjectMapper();

    private final JdbcClient jdbc = mock(JdbcClient.class);
    private final JdbcClient.StatementSpec spec = mock(JdbcClient.StatementSpec.class);
    private final JdbcApprovalRepository repository = new JdbcApprovalRepository(jdbc, MAPPER);

    @BeforeEach
    void stubStatement() {
        when(jdbc.sql(anyString())).thenReturn(spec);
        when(spec.param(anyString(), any())).thenReturn(spec);
    }

    @Test
    void saveWritesTheApprovalRow() {
        when(spec.update()).thenReturn(1);
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH, List.of(),
                ApprovalStatus.PENDING, REQUESTED_AT, null, null);

        repository.save(approval);

        verify(spec).param("approvalId", UUID.fromString(approval.approvalId().value()));
        verify(spec).param("taskId", UUID.fromString(approval.taskId().value()));
        verify(spec).param("operationsHash", HASH);
        verify(spec).param("operations", "[]");
        verify(spec).param("status", "PENDING");
        verify(spec).param("requestedAt", REQUESTED_AT.atOffset(ZoneOffset.UTC));
        verify(spec).param(eq("decidedAt"), isNull());
        verify(spec).param(eq("decidedBy"), isNull());
        verify(spec).update();
    }

    @Test
    void saveTranslatesADuplicateTaskHashToAConflict() {
        when(spec.update()).thenThrow(new DuplicateKeyException("uq_agent_approvals_task_hash"));
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH, List.of(),
                ApprovalStatus.PENDING, REQUESTED_AT, null, null);

        BizException exception = assertThrows(BizException.class, () -> repository.save(approval));

        assertEquals(CommunalErrorCode.CONFLICT, exception.errorCode());
    }

    @Test
    void operationsSurviveTheJsonbRoundTrip() throws Exception {
        when(spec.update()).thenReturn(1);
        Operation operation = operation();
        OperationApproval approval = new OperationApproval(Id.generate(), operation.taskId(), HASH,
                List.of(operation), ApprovalStatus.PENDING, REQUESTED_AT, null, null);

        repository.save(approval);

        ArgumentCaptor<Object> persisted = ArgumentCaptor.forClass(Object.class);
        verify(spec).param(eq("operations"), persisted.capture());
        String json = (String) persisted.getValue();
        assertEquals(List.of(operation), MAPPER.readValue(json, new TypeReference<List<Operation>>() {
        }));
        ResultSet resultSet = pendingRow();
        when(resultSet.getString("operations")).thenReturn(json);

        assertEquals(List.of(operation), JdbcApprovalRepository.mapApproval(resultSet, MAPPER).operations());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findByIdMapsTheRow() {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH, List.of(),
                ApprovalStatus.PENDING, REQUESTED_AT, null, null);
        JdbcClient.MappedQuerySpec<OperationApproval> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(approval));

        assertEquals(Optional.of(approval), repository.findById(approval.approvalId()));

        verify(spec).param("approvalId", UUID.fromString(approval.approvalId().value()));
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void findPendingByTaskMapsTheRow() {
        Id taskId = Id.generate();
        OperationApproval approval = new OperationApproval(Id.generate(), taskId, HASH, List.of(),
                ApprovalStatus.PENDING, REQUESTED_AT, null, null);
        JdbcClient.MappedQuerySpec<OperationApproval> query = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(query).when(spec).query(any(RowMapper.class));
        when(query.optional()).thenReturn(Optional.of(approval));

        assertEquals(Optional.of(approval), repository.findPendingByTask(taskId));

        verify(spec).param("taskId", UUID.fromString(taskId.value()));
    }

    @Test
    void decideReturnsTrueWhenThePendingRowWasUpdated() {
        Id approvalId = Id.generate();
        when(spec.update()).thenReturn(1);

        assertTrue(repository.decide(approvalId, ApprovalStatus.APPROVED, "reviewer-1"));

        verify(spec).param("status", "APPROVED");
        verify(spec).param("decidedBy", "reviewer-1");
        verify(spec).param("approvalId", UUID.fromString(approvalId.value()));
        verify(spec).update();
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchPagesAllStatusesWhenNoFilterIsGiven() {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.generate(), HASH, List.of(),
                ApprovalStatus.PENDING, REQUESTED_AT, null, null);
        JdbcClient.MappedQuerySpec<Long> count = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(count).when(spec).query(Long.class);
        when(count.single()).thenReturn(3L);
        JdbcClient.MappedQuerySpec<OperationApproval> rows = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(rows).when(spec).query(any(RowMapper.class));
        when(rows.list()).thenReturn(List.of(approval));

        PageResponse<OperationApproval> found = repository.search(new ApprovalSearchCriteria(null),
                PageRequest.of(1, 2));

        assertEquals(List.of(approval), found.items());
        assertEquals(3, found.total());
        assertEquals(1, found.page());
        assertEquals(2, found.size());
        assertFalse(found.hasNext());
        verify(spec).param("limit", 2);
        verify(spec).param("offset", 2L);
        verify(spec, never()).param(eq("status"), anyString());
    }

    @Test
    @SuppressWarnings({"unchecked", "rawtypes"})
    void searchBindsTheStatusFilterForBothCountAndRows() {
        JdbcClient.MappedQuerySpec<Long> count = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(count).when(spec).query(Long.class);
        when(count.single()).thenReturn(1L);
        JdbcClient.MappedQuerySpec<OperationApproval> rows = mock(JdbcClient.MappedQuerySpec.class);
        doReturn(rows).when(spec).query(any(RowMapper.class));
        when(rows.list()).thenReturn(List.of());

        PageResponse<OperationApproval> found = repository.search(
                new ApprovalSearchCriteria(ApprovalStatus.PENDING), PageRequest.of(0, 20));

        assertEquals(List.of(), found.items());
        assertEquals(1, found.total());
        verify(spec, times(2)).param("status", "PENDING");
    }

    @Test
    void cancelPendingByTaskCancelsEveryPendingRowOfTheTask() {
        Id taskId = Id.generate();
        when(spec.update()).thenReturn(2);

        assertEquals(2, repository.cancelPendingByTask(taskId));

        verify(spec).param("decidedBy", OperationApproval.SYSTEM_DECIDER);
        verify(spec).param("taskId", UUID.fromString(taskId.value()));
        verify(spec).update();
    }

    @Test
    void decideReturnsFalseWhenNoPendingRowExists() {
        when(spec.update()).thenReturn(0);

        assertFalse(repository.decide(Id.generate(), ApprovalStatus.REJECTED, "reviewer-1"));
    }

    @Test
    void decideRejectsPendingAsADecision() {
        BizException exception = assertThrows(BizException.class,
                () -> repository.decide(Id.generate(), ApprovalStatus.PENDING, "reviewer-1"));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void decideRejectsCancelledAsADecision() {
        BizException exception = assertThrows(BizException.class,
                () -> repository.decide(Id.generate(), ApprovalStatus.CANCELLED, "reviewer-1"));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void decideRejectsABlankDecider() {
        BizException exception = assertThrows(BizException.class,
                () -> repository.decide(Id.generate(), ApprovalStatus.APPROVED, " "));

        assertEquals(CommunalErrorCode.INVALID_ARGUMENT, exception.errorCode());
        verifyNoInteractions(jdbc);
    }

    @Test
    void mapApprovalReadsAPendingRow() throws Exception {
        ResultSet resultSet = pendingRow();

        OperationApproval approval = JdbcApprovalRepository.mapApproval(resultSet, MAPPER);

        assertEquals(ApprovalStatus.PENDING, approval.status());
        assertEquals(REQUESTED_AT, approval.requestedAt());
        assertEquals(List.of(), approval.operations());
        assertNull(approval.decidedAt());
        assertNull(approval.decidedBy());
    }

    @Test
    void mapApprovalReadsADecidedRow() throws Exception {
        ResultSet resultSet = pendingRow();
        when(resultSet.getString("status")).thenReturn("REJECTED");
        when(resultSet.getObject("decided_at", OffsetDateTime.class))
                .thenReturn(DECIDED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getString("decided_by")).thenReturn("reviewer-1");

        OperationApproval approval = JdbcApprovalRepository.mapApproval(resultSet, MAPPER);

        assertEquals(ApprovalStatus.REJECTED, approval.status());
        assertEquals(DECIDED_AT, approval.decidedAt());
        assertEquals("reviewer-1", approval.decidedBy());
    }

    @Test
    void mapApprovalReadsACancelledRow() throws Exception {
        ResultSet resultSet = pendingRow();
        when(resultSet.getString("status")).thenReturn("CANCELLED");
        when(resultSet.getObject("decided_at", OffsetDateTime.class))
                .thenReturn(DECIDED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getString("decided_by")).thenReturn(OperationApproval.SYSTEM_DECIDER);

        OperationApproval approval = JdbcApprovalRepository.mapApproval(resultSet, MAPPER);

        assertEquals(ApprovalStatus.CANCELLED, approval.status());
        assertEquals(DECIDED_AT, approval.decidedAt());
        assertEquals(OperationApproval.SYSTEM_DECIDER, approval.decidedBy());
    }

    @Test
    void mapApprovalRejectsMalformedOperationsJson() throws Exception {
        ResultSet resultSet = pendingRow();
        when(resultSet.getString("operations")).thenReturn("not-json");

        BizException exception = assertThrows(BizException.class,
                () -> JdbcApprovalRepository.mapApproval(resultSet, MAPPER));

        assertEquals(CommunalErrorCode.INTERNAL_ERROR, exception.errorCode());
    }

    @Test
    void statusFromDatabaseRejectsUnknownAndMissingValues() {
        assertEquals(CommunalErrorCode.INTERNAL_ERROR, assertThrows(BizException.class,
                () -> JdbcApprovalRepository.statusFromDatabase("DRAFT")).errorCode());
        assertEquals(CommunalErrorCode.INTERNAL_ERROR, assertThrows(BizException.class,
                () -> JdbcApprovalRepository.statusFromDatabase(null)).errorCode());
    }

    @Test
    void rejectsANullJdbcClientOrMapper() {
        assertThrows(BizException.class, () -> new JdbcApprovalRepository(null, MAPPER));
        assertThrows(BizException.class, () -> new JdbcApprovalRepository(jdbc, null));
    }

    private static Operation operation() {
        return new Operation(Id.generate(), Id.generate(), "element.update",
                new OperationTarget(Id.generate(), Id.generate()),
                Map.of("nested", Map.of("sizes", List.of(1, 2))),
                new OperationPreconditions("a".repeat(64), List.of(new FieldPrecondition("content.text", "hello"))),
                MutationId.of("task-1-op-1"), 7);
    }

    private static ResultSet pendingRow() throws Exception {
        ResultSet resultSet = mock(ResultSet.class);
        when(resultSet.getString("approval_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("task_id")).thenReturn(Id.generate().value());
        when(resultSet.getString("operations_hash")).thenReturn(HASH);
        when(resultSet.getString("operations")).thenReturn("[]");
        when(resultSet.getString("status")).thenReturn("PENDING");
        when(resultSet.getObject("requested_at", OffsetDateTime.class))
                .thenReturn(REQUESTED_AT.atOffset(ZoneOffset.UTC));
        when(resultSet.getObject("decided_at", OffsetDateTime.class)).thenReturn(null);
        return resultSet;
    }
}
