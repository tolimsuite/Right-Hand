package cn.tolim.righthand.communal.event;

public record ProjectCascadeDeletingEvent(Long projectId, Long ownerUserId, Long sourceSnapshotId) {}
