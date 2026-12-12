package cn.tolim.righthand.request.dto;

import java.util.List;

public record AuditEventsView(List<AuditEventView> items, int limit) {
}
