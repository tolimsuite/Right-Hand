package cn.tolim.righthand.agent.api;

public record KernelRememberRequestDto(String sessionId, String userText, String assistantText) {
}
