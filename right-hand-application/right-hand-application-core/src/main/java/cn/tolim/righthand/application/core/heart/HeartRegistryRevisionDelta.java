package cn.tolim.righthand.application.core.heart;

import java.util.List;

public record HeartRegistryRevisionDelta(int currentRevision, List<Change> changes) {
    public record Change(int revision, String routeKey, String changeType) {}
}
