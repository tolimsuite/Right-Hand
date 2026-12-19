package cn.tolim.righthand.application.core.media.admission;

import cn.tolim.righthand.application.core.billing.dto.BillingBudgetContext;

public class MediaSubmissionNotEnteredException extends RuntimeException {
    private final String evidenceCode;
    private final BillingBudgetContext budgetContext;

    public MediaSubmissionNotEnteredException(String evidenceCode, Throwable cause) {
        this(evidenceCode, cause, null);
    }

    public MediaSubmissionNotEnteredException(
            String evidenceCode, Throwable cause, BillingBudgetContext budgetContext) {
        super(evidenceCode == null ? "MEDIA_SUBMISSION_NOT_ENTERED" : evidenceCode, cause);
        this.evidenceCode = evidenceCode == null ? "MEDIA_SUBMISSION_NOT_ENTERED" : evidenceCode;
        this.budgetContext = budgetContext;
    }

    public String getEvidenceCode() {
        return evidenceCode;
    }

    public BillingBudgetContext getBudgetContext() {
        return budgetContext;
    }
}
