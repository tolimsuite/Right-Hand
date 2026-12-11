package cn.tolim.righthand.request.api;

import java.util.List;

public record AuditEventsView(List<AuditEventView> items, int limit) {
}
