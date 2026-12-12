package cn.tolim.righthand.sse.stream;

import cn.tolim.righthand.communal.error.BizException;
import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public final class SseCursor {

    public static final String AFTER_PARAMETER = "after";
    public static final String LAST_EVENT_ID_HEADER = "Last-Event-ID";
    public static final long NO_CURSOR = 0L;

    // Ported from open-ai-canvas (MIT), backend/internal/handler/routes.go (taskTextEventCursor).
    public static long resolve(String after, String lastEventId) {
        return Math.max(parse(AFTER_PARAMETER, after), parse(LAST_EVENT_ID_HEADER, lastEventId));
    }

    private static long parse(String name, String raw) {
        if (raw == null || raw.isEmpty()) {
            return NO_CURSOR;
        }
        long value;
        try {
            value = Long.parseLong(raw);
        } catch (NumberFormatException invalid) {
            throw new BizException(CommunalErrorCode.INVALID_ARGUMENT, invalid, name);
        }
        return Validate.range(value, name, 0, Long.MAX_VALUE);
    }

    private SseCursor() {
    }
}
