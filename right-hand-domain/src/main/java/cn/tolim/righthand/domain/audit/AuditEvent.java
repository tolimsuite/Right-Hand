package cn.tolim.righthand.domain.audit;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.Collections;
import java.util.LinkedHashMap;
import java.util.Map;
import java.util.regex.Pattern;

public record AuditEvent(Id eventId, String code, String actorId, Instant occurredAt,
                         Map<String, Object> details) {

    private static final Pattern CODE_PATTERN = Pattern.compile("^[A-Z][A-Z0-9_]*$");

    public AuditEvent {
        Validate.notNull(eventId, "eventId");
        Validate.matches(code, "code", CODE_PATTERN);
        Validate.isTrue(actorId == null || !actorId.isBlank(), CommunalErrorCode.INVALID_ARGUMENT, "actorId");
        Validate.notNull(occurredAt, "occurredAt");
        details = details == null ? Map.of() : Collections.unmodifiableMap(new LinkedHashMap<>(details));
    }
}
