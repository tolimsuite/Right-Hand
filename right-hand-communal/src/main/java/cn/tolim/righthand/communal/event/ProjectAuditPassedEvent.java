package cn.tolim.righthand.communal.event;

import java.time.Instant;

public record ProjectAuditPassedEvent(Long projectId, Long ownerUserId, Instant approvedAt) {}
