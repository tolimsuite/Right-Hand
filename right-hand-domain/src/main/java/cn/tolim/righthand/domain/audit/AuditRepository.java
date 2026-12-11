package cn.tolim.righthand.domain.audit;

import cn.tolim.righthand.communal.id.TimeRange;

import java.util.List;

public interface AuditRepository {

    void append(AuditEvent event);

    List<AuditEvent> findByTimeRange(TimeRange range, int limit);
}
