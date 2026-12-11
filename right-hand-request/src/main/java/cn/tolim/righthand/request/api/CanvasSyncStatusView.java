package cn.tolim.righthand.request.api;

import java.util.List;

public record CanvasSyncStatusView(List<LeaseView> leases, int activeTasks) {

    public record LeaseView(String nodeId, String holder, String expiresAt) {
    }
}
