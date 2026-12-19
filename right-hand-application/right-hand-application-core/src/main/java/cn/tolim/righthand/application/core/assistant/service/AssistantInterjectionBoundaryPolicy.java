package cn.tolim.righthand.application.core.assistant.service;

public final class AssistantInterjectionBoundaryPolicy {
    private AssistantInterjectionBoundaryPolicy() {}

    public static boolean needsSettlementInspection(String status) {
        return "PAUSED".equals(status) || "WAITING_APPROVAL".equals(status);
    }

    public static Route route(String status, boolean hasOutstandingExecution) {
        if ("RUNNING".equals(status) || "RECONCILING".equals(status)) return Route.DEFERRED_REPLAN;
        if (!needsSettlementInspection(status)) return Route.BUFFERED;
        if (hasOutstandingExecution) return Route.DEFERRED_REPLAN;
        return "PAUSED".equals(status) ? Route.PAUSED_REPLAN : Route.QUIESCENT_REPLAN;
    }

    public enum Route {
        BUFFERED,
        DEFERRED_REPLAN,
        PAUSED_REPLAN,
        QUIESCENT_REPLAN
    }
}
