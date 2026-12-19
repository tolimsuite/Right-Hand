package cn.tolim.righthand.application.core.runtime.assistant;

public interface AssistantLoopCoordinator {
    AssistantLoopAdvanceResult advance(Long runId, Long expectedStateRevision, RuntimeLease lease);

    AssistantLoopReconcileResult reconcile(Long runId, RuntimeLease lease);
}
