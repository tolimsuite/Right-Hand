package cn.tolim.righthand.application.core.runtime.assistant;

import java.util.Date;
import lombok.Data;

@Data
public class AssistantLoopReconcileResult {
    private Long runId;
    private Long stateRevision;
    private String status;
    private boolean recovered;
    private Date nextRetryAt;
}
