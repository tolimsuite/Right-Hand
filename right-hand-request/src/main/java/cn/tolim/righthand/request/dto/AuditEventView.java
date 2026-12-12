package cn.tolim.righthand.request.dto;

import java.util.Map;

public record AuditEventView(String eventId, String code, String actorId, String occurredAt,
                             Map<String, Object> details) {
}
