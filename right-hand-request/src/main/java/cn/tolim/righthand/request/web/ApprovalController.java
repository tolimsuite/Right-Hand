package cn.tolim.righthand.request.web;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.domain.approval.ApprovalRepository;
import cn.tolim.righthand.domain.approval.ApprovalStatus;
import cn.tolim.righthand.domain.approval.OperationApproval;
import cn.tolim.righthand.request.api.ApprovalCreateRequest;
import cn.tolim.righthand.request.api.ApprovalDecisionRequest;
import cn.tolim.righthand.request.api.ApprovalView;
import jakarta.validation.Valid;
import org.springframework.http.ResponseEntity;
import org.springframework.web.bind.annotation.GetMapping;
import org.springframework.web.bind.annotation.PathVariable;
import org.springframework.web.bind.annotation.PostMapping;
import org.springframework.web.bind.annotation.RequestBody;
import org.springframework.web.bind.annotation.RequestMapping;
import org.springframework.web.bind.annotation.RestController;

import java.net.URI;
import java.time.Instant;

// Ported from zhush-boot4-ai-parent, agent approval compare-and-set; decisions are not yet wired into the task worker.
@RestController
@RequestMapping(ApiRoutes.V1 + "/approvals")
public class ApprovalController {

    private static final String BASE_PATH = ApiRoutes.V1 + "/approvals";

    private final ApprovalRepository approvalRepository;

    public ApprovalController(ApprovalRepository approvalRepository) {
        this.approvalRepository = approvalRepository;
    }

    @PostMapping
    public ResponseEntity<ApprovalView> create(@Valid @RequestBody ApprovalCreateRequest request) {
        OperationApproval approval = new OperationApproval(Id.generate(), Id.of(request.taskId()),
                request.operationsHash(), ApprovalStatus.PENDING, Instant.now(), null, null);
        approvalRepository.save(approval);
        return ResponseEntity.created(URI.create(BASE_PATH + "/" + approval.approvalId().value()))
                .body(toView(approval));
    }

    @GetMapping("/{approvalId}")
    public ApprovalView find(@PathVariable("approvalId") String approvalId) {
        return toView(requireApproval(approvalId));
    }

    @PostMapping("/{approvalId}/approve")
    public ApprovalView approve(@PathVariable("approvalId") String approvalId,
                                @Valid @RequestBody ApprovalDecisionRequest request) {
        return decide(approvalId, ApprovalStatus.APPROVED, request.decidedBy());
    }

    @PostMapping("/{approvalId}/reject")
    public ApprovalView reject(@PathVariable("approvalId") String approvalId,
                               @Valid @RequestBody ApprovalDecisionRequest request) {
        return decide(approvalId, ApprovalStatus.REJECTED, request.decidedBy());
    }

    private ApprovalView decide(String approvalId, ApprovalStatus status, String decidedBy) {
        if (!approvalRepository.decide(Id.of(approvalId), status, decidedBy)) {
            OperationApproval current = requireApproval(approvalId);
            throw new BizException(CommunalErrorCode.CONFLICT, current.status().name());
        }
        return toView(requireApproval(approvalId));
    }

    private OperationApproval requireApproval(String approvalId) {
        return approvalRepository.findById(Id.of(approvalId))
                .orElseThrow(() -> new BizException(CommunalErrorCode.NOT_FOUND, approvalId));
    }

    private static ApprovalView toView(OperationApproval approval) {
        return new ApprovalView(approval.approvalId().value(), approval.taskId().value(),
                approval.operationsHash(), approval.status().name(), approval.requestedAt().toString(),
                approval.decidedAt() == null ? null : approval.decidedAt().toString(), approval.decidedBy());
    }
}
