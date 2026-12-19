package cn.tolim.righthand.application.core.media.reconciliation;

import cn.tolim.righthand.application.core.media.provider.ProviderSubmitResult;
import cn.tolim.righthand.application.core.platform.domain.media.RightHandMediaTask;
import java.util.Map;
import java.util.Optional;

public interface MediaSubmissionReconciliationService {
    MediaSubmissionEvidenceVerdict recordProviderReceipt(RightHandMediaTask task, ProviderSubmitResult result);

    void recordOutcomeUnknown(RightHandMediaTask task, Throwable cause);

    boolean hasRecoverableReceipt(RightHandMediaTask task);

    Optional<AuthoritativeTerminalBillingEvidence> loadTerminalBillingEvidence(RightHandMediaTask task);

    int reconcileDueSubmissions(int batchSize);

    boolean reconcileDueSubmission(Long taskId);

    boolean reconcileSubmissionNow(Long taskId);

    default Optional<String> loadLocalReviewReason(Long taskId) {
        return Optional.empty();
    }

    void recordOperatorTerminalFailure(RightHandMediaTask task, Long operatorId, String reason);

    void recordLocalTerminalFailure(
            RightHandMediaTask task, cn.tolim.righthand.application.core.media.model.MediaTaskFailureReason reason);

    record AuthoritativeTerminalBillingEvidence(String taskStatus, Map<String, Object> usageData) {}
}
