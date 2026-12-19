package cn.tolim.righthand.application.core.runtime.assistant;

final class AssistantOutputContractException extends IllegalArgumentException {
    static final String CODE = "AGENT_OUTPUT_CONTRACT_INVALID";

    AssistantOutputContractException() {
        super(CODE);
    }
}
