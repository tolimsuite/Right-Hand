package cn.tolim.righthand.task.history;

import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record CreationHistoryEntry(CreationHistoryType type, Instant at, String refId, String summary) {

    public CreationHistoryEntry {
        Validate.notNull(type, "type");
        Validate.notNull(at, "at");
        Validate.notBlank(refId, "refId");
        Validate.notNull(summary, "summary");
    }
}
