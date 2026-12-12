package cn.tolim.righthand.domain.memory;

public interface MemoryKernelGateway {

    String recall(String sessionId, String prompt);

    void remember(String sessionId, String userText, String assistantText);
}
