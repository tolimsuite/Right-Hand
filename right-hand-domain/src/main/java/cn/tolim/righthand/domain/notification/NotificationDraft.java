package cn.tolim.righthand.domain.notification;

import cn.tolim.righthand.communal.error.CommunalErrorCode;
import cn.tolim.righthand.communal.validation.Validate;

public record NotificationDraft(NotificationType type, String title, String body, String refType, String refId) {

    static final int TITLE_MAX_LENGTH = 200;
    static final int BODY_MAX_LENGTH = 4000;
    static final int REF_TYPE_MAX_LENGTH = 32;
    static final int REF_ID_MAX_LENGTH = 64;

    public NotificationDraft {
        Validate.notNull(type, "type");
        Validate.notBlank(title, "title");
        Validate.lengthBetween(title, "title", 1, TITLE_MAX_LENGTH);
        Validate.notBlank(body, "body");
        Validate.lengthBetween(body, "body", 1, BODY_MAX_LENGTH);
        validateReference(refType, refId);
    }

    static void validateReference(String refType, String refId) {
        boolean hasType = refType != null && !refType.isBlank();
        boolean hasId = refId != null && !refId.isBlank();
        // A dangling reference would point at half a resource, so the pair is required together.
        Validate.isTrue(hasType == hasId, CommunalErrorCode.INVALID_ARGUMENT, "reference");
        if (hasType) {
            Validate.lengthBetween(refType, "refType", 1, REF_TYPE_MAX_LENGTH);
            Validate.lengthBetween(refId, "refId", 1, REF_ID_MAX_LENGTH);
        }
    }
}
