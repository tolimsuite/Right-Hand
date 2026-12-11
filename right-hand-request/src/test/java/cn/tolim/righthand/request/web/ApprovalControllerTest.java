package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import org.junit.jupiter.api.Test;
import org.springframework.test.web.servlet.MockMvc;
import org.springframework.test.web.servlet.setup.MockMvcBuilders;

import java.time.Instant;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.Optional;

import static org.junit.jupiter.api.Assertions.assertEquals;
import static org.junit.jupiter.api.Assertions.assertNotNull;
import static org.junit.jupiter.api.Assertions.assertTrue;
import static org.springframework.http.MediaType.APPLICATION_JSON;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.get;
import static org.springframework.test.web.servlet.request.MockMvcRequestBuilders.post;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.header;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.jsonPath;
import static org.springframework.test.web.servlet.result.MockMvcResultMatchers.status;

class ApprovalControllerTest {

    private static final String HASH = "d".repeat(64);

    private final InMemoryApprovalRepository approvals = new InMemoryApprovalRepository();
    private final MockMvc mockMvc = MockMvcBuilders
            .standaloneSetup(new ApprovalController(approvals))
            .setControllerAdvice(new GlobalExceptionHandler())
            .addFilters(new RequestContextFilter())
            .build();

    @Test
    void createStoresAPendingApprovalAndReturns201() throws Exception {
        Id taskId = Id.generate();

        mockMvc.perform(post("/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"%s","operationsHash":"%s"}
                                """.formatted(taskId.value(), HASH)))
                .andExpect(status().isCreated())
                .andExpect(header().exists("Location"))
                .andExpect(jsonPath("$.taskId").value(taskId.value()))
                .andExpect(jsonPath("$.operationsHash").value(HASH))
                .andExpect(jsonPath("$.status").value("PENDING"))
                .andExpect(jsonPath("$.decidedAt").doesNotExist())
                .andExpect(jsonPath("$.decidedBy").doesNotExist());

        assertEquals(1, approvals.store.size());
        OperationApproval saved = approvals.store.values().iterator().next();
        assertEquals(ApprovalStatus.PENDING, saved.status());
        assertEquals(taskId, saved.taskId());
    }

    @Test
    void createRejectsAMalformedOperationsHash() throws Exception {
        mockMvc.perform(post("/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"%s","operationsHash":"short"}
                                """.formatted(Id.generate().value())))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void createRejectsANonUuidTaskId() throws Exception {
        mockMvc.perform(post("/v1/approvals")
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"taskId":"not-a-uuid","operationsHash":"%s"}
                                """.formatted(HASH)))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertTrue(approvals.store.isEmpty());
    }

    @Test
    void findReturnsTheStoredApproval() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(get("/v1/approvals/{approvalId}", approval.approvalId().value()))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.approvalId").value(approval.approvalId().value()))
                .andExpect(jsonPath("$.status").value("PENDING"));
    }

    @Test
    void findReturns404ForAnUnknownApproval() throws Exception {
        mockMvc.perform(get("/v1/approvals/{approvalId}", Id.generate().value()))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    @Test
    void approveDecidesThePendingApprovalOnce() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(post("/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("APPROVED"))
                .andExpect(jsonPath("$.decidedBy").value("reviewer-1"))
                .andExpect(jsonPath("$.decidedAt").isNotEmpty());

        mockMvc.perform(post("/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-2"}
                                """))
                .andExpect(status().isConflict())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1009"));

        assertEquals("reviewer-1", approvals.store.get(approval.approvalId()).decidedBy());
    }

    @Test
    void rejectDecidesThePendingApproval() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(post("/v1/approvals/{approvalId}/reject", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-1"}
                                """))
                .andExpect(status().isOk())
                .andExpect(jsonPath("$.status").value("REJECTED"))
                .andExpect(jsonPath("$.decidedBy").value("reviewer-1"));
    }

    @Test
    void decisionRequiresADecider() throws Exception {
        OperationApproval approval = approvals.pending(Id.generate());

        mockMvc.perform(post("/v1/approvals/{approvalId}/approve", approval.approvalId().value())
                        .contentType(APPLICATION_JSON)
                        .content("{}"))
                .andExpect(status().isBadRequest())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1000"));

        assertEquals(ApprovalStatus.PENDING, approvals.store.get(approval.approvalId()).status());
    }

    @Test
    void decideOfAnUnknownApprovalReturns404() throws Exception {
        mockMvc.perform(post("/v1/approvals/{approvalId}/approve", Id.generate().value())
                        .contentType(APPLICATION_JSON)
                        .content("""
                                {"decidedBy":"reviewer-1"}
                                """))
                .andExpect(status().isNotFound())
                .andExpect(jsonPath("$.code").value("COMMUNAL_1008"));
    }

    private static final class InMemoryApprovalRepository implements ApprovalRepository {

        private final Map<Id, OperationApproval> store = new LinkedHashMap<>();

        OperationApproval pending(Id taskId) {
            OperationApproval approval = new OperationApproval(Id.generate(), taskId, HASH,
                    ApprovalStatus.PENDING, Instant.parse("2026-12-12T00:00:00Z"), null, null);
            store.put(approval.approvalId(), approval);
            return approval;
        }

        @Override
        public void save(OperationApproval approval) {
            store.put(approval.approvalId(), approval);
        }

        @Override
        public Optional<OperationApproval> findById(Id approvalId) {
            return Optional.ofNullable(store.get(approvalId));
        }

        @Override
        public Optional<OperationApproval> findPendingByTask(Id taskId) {
            return store.values().stream()
                    .filter(approval -> approval.taskId().equals(taskId)
                            && approval.status() == ApprovalStatus.PENDING)
                    .findFirst();
        }

        @Override
        public boolean decide(Id approvalId, ApprovalStatus status, String decidedBy) {
            OperationApproval current = store.get(approvalId);
            if (current == null || current.status() != ApprovalStatus.PENDING) {
                return false;
            }
            assertNotNull(decidedBy);
            store.put(approvalId, new OperationApproval(current.approvalId(), current.taskId(),
                    current.operationsHash(), status, current.requestedAt(), Instant.now(), decidedBy));
            return true;
        }
    }
}
