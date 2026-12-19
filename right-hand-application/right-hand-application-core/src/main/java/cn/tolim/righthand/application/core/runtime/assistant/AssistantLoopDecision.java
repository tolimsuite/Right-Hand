package cn.tolim.righthand.application.core.runtime.assistant;

import lombok.Data;

@Data
public class AssistantLoopDecision {
    private String protocolVersion;
    private String decisionId;
    private Long observedRunRevision;
    private Long observedPlanRevision;
    private String action;
    private String decisionJson;
    private String visibleText;
}
