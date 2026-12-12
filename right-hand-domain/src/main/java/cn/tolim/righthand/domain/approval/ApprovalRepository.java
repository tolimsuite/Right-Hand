package cn.tolim.righthand.domain.approval;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.pagination.PageRequest;
import cn.tolim.righthand.communal.pagination.PageResponse;

import java.util.Optional;

public interface ApprovalRepository {

    void save(OperationApproval approval);

    Optional<OperationApproval> findById(Id approvalId);

    Optional<OperationApproval> findPendingByTask(Id taskId);

    PageResponse<OperationApproval> search(ApprovalSearchCriteria criteria, PageRequest page);

    int cancelPendingByTask(Id taskId);

    boolean decide(Id approvalId, ApprovalStatus status, String decidedBy);
}
