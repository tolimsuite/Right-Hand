package cn.tolim.righthand.application.core.runtime.assistant;

public interface AssistantModuleExtension {
    String moduleCode();

    String agentCode();

    default boolean supportsTransport(String transport) {
        return true;
    }

    default boolean supportsStreaming(String transport) {
        return false;
    }

    default String realtimeWebSocketPath(String transport) {
        return null;
    }

    default boolean supportsConversationBudget() {
        return false;
    }

    default boolean automaticExecutionRequired() {
        return false;
    }

    default boolean usesExecutionBudget() {
        return true;
    }

    default java.util.Set<String> optionalDiscoveryToolCodes() {
        return java.util.Set.of();
    }

    default AssistantLoopBinding constrainActiveBinding(AssistantLoopBinding binding) {
        return binding;
    }

    default java.util.Set<String> retainedReceiptToolCodes() {
        return java.util.Set.of();
    }
}
