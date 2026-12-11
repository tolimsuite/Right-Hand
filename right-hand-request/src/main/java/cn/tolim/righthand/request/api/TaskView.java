package cn.tolim.righthand.request.api;

public record TaskView(String taskId, String canvasId, String status, String providerId, String modelId,
                       String failureCode, String failureMessage, int attemptCount, String createdAt) {
}
