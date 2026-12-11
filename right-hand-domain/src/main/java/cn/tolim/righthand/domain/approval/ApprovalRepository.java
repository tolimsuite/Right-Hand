package cn.tolim.righthand.domain.approval;

import cn.tolim.righthand.communal.id.Id;

import java.util.Optional;

public interface ApprovalRepository {

    void save(OperationApproval approval);

    Optional<OperationApproval> findById(Id approvalId);

    Optional<OperationApproval> findPendingByTask(Id taskId);

    boolean decide(Id approvalId, ApprovalStatus status, String decidedBy);
}
