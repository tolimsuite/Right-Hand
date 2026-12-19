package cn.tolim.righthand.application.core.runtime.assistant;

import lombok.Data;

@Data
public class AssistantLoopAdvanceResult {
    private Long runId;
    private Long stateRevision;
    private String status;
    private String action;
    private Long mediaTaskId;
    private String nextAction;
}
