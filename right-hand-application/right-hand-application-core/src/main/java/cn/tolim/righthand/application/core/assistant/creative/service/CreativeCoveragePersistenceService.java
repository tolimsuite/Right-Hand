package cn.tolim.righthand.application.core.assistant.creative.service;

import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeAuditRequests;
import cn.tolim.righthand.application.core.assistant.creative.vo.CreativeViews;
import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolInvocation;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolPreparedInvocation;

public interface CreativeCoveragePersistenceService {
    PreparedCoverage prepare(RuntimeToolInvocation invocation, CreativeAuditRequests.CoverageMark request);

    CreativeViews.CoverageReceipt persist(
            RuntimeToolPreparedInvocation invocation,
            CreativeAuditRequests.PreparedCoverageMark prepared,
            RuntimeOperationSubmissionClaim claim);

    record PreparedCoverage(
            CreativeAuditRequests.PreparedCoverageMark payload, AssistantRequests.ContextRef targetRef) {}

    final class ReceiptMissingException extends RuntimeException {
        public ReceiptMissingException() {
            super("Creative coverage receipt is unavailable for reconciliation");
        }
    }
}
