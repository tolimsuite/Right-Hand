package cn.tolim.righthand.application.core.runtime.assistant;

public interface AssistantLoopExecutor {
    String supportedProtocolVersion();

    default boolean supportsContextPreparation() {
        return false;
    }

    AssistantLoopSubmission prepareIteration(AssistantLoopExecutionContext context);

    AssistantLoopDecision parseDecision(AssistantLoopModelResult persistedResult, AssistantLoopBinding binding);
}
