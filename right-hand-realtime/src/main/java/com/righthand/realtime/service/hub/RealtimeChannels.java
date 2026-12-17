package com.righthand.realtime.service.hub;

public final class RealtimeChannels {
    private RealtimeChannels() {
    }

    public static String imageGeneration(long taskId) {
        requirePositive(taskId, "taskId");
        return "image-generation:" + taskId;
    }

    public static String workspace(long workspaceId) {
        requirePositive(workspaceId, "workspaceId");
        return "workspace:" + workspaceId;
    }

    public static String user(long userId) {
        requirePositive(userId, "userId");
        return "user:" + userId;
    }

    public static String assistantSession(long sessionId) {
        requirePositive(sessionId, "sessionId");
        return "assistant-session:" + sessionId;
    }

    public static String skillRun(long runId) {
        requirePositive(runId, "runId");
        return "skill-run:" + runId;
    }

    private static void requirePositive(long value, String name) {
        if (value < 1) {
            throw new IllegalArgumentException(name + " must be positive: " + value);
        }
    }
}
