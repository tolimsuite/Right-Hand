package cn.tolim.righthand.application.core.runtime.assistant;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeApproval;
import java.util.Date;

public final class AssistantApprovalAcceptance {
    private AssistantApprovalAcceptance() {}

    public static boolean acceptedWithinQuoteWindow(RightHandRuntimeApproval approval, Date now) {
        return approval != null
                && "ACCEPTED".equals(approval.getStatus())
                && now != null
                && approval.getAcceptedAt() != null
                && approval.getExpiresAt() != null
                && !approval.getAcceptedAt().after(now)
                && approval.getAcceptedAt().before(approval.getExpiresAt());
    }
}
