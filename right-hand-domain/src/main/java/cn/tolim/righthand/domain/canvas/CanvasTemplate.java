package cn.tolim.righthand.domain.canvas;

import cn.tolim.righthand.communal.id.Id;
import cn.tolim.righthand.communal.validation.Validate;

import java.time.Instant;

public record CanvasTemplate(Id templateId, String name, String description, String category,
                             Canvas snapshot, CanvasDocument document, Instant createdAt) {

    public static final int MAX_NAME_LENGTH = 120;
    public static final int MAX_DESCRIPTION_LENGTH = 2000;
    public static final int MAX_CATEGORY_LENGTH = 64;

    public CanvasTemplate {
        Validate.notNull(templateId, "templateId");
        Validate.notBlank(name, "name");
        Validate.lengthBetween(name, "name", 1, MAX_NAME_LENGTH);
        if (description != null) {
            Validate.lengthBetween(description, "description", 1, MAX_DESCRIPTION_LENGTH);
        }
        if (category != null) {
            Validate.lengthBetween(category, "category", 1, MAX_CATEGORY_LENGTH);
        }
        Validate.notNull(snapshot, "snapshot");
        Validate.notNull(document, "document");
        Validate.notNull(createdAt, "createdAt");
    }
}
