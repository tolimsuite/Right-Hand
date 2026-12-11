package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;
import java.util.Set;
import java.util.regex.Pattern;

public record CanvasShare(Id shareId, Id canvasId, String token, Instant createdAt, Instant expiresAt,
                          Set<CanvasShareField> fields) {

    private static final Pattern URL_SAFE_TOKEN = Pattern.compile("^[A-Za-z0-9_-]{43}$");

    public CanvasShare {
        Validate.notNull(shareId, "shareId");
        Validate.notNull(canvasId, "canvasId");
        Validate.matches(token, "token", URL_SAFE_TOKEN);
        Validate.notNull(createdAt, "createdAt");
        fields = Set.copyOf(Validate.notNull(fields, "fields"));
        Validate.isTrue(!fields.isEmpty(), CommunalErrorCode.INVALID_ARGUMENT, "fields");
    }

    public boolean expiredAt(Instant now) {
        Validate.notNull(now, "now");
        return expiresAt != null && !now.isBefore(expiresAt);
    }

    public boolean exposes(CanvasShareField field) {
        return fields.contains(field);
    }
}
