package cn.tolim.righthand.request.api;

import java.util.Map;

public record AuditEventView(String eventId, String code, String actorId, String occurredAt,
                             Map<String, Object> details) {
}
