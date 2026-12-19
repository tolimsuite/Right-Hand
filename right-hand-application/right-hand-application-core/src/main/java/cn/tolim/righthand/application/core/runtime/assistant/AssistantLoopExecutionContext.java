package cn.tolim.righthand.application.core.runtime.assistant;

import lombok.Data;

@Data
public class AssistantLoopExecutionContext {
    private Long runId;
    private Long stateRevision;
    private Long planRevision;
    private Integer iteration;
    private String protocolVersion;
    private String requestJson;
    private AssistantLoopBinding binding;
}
