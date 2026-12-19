package cn.tolim.righthand.application.core.skill.executor;

import lombok.Builder;
import lombok.Value;

@Value
@Builder
public class SkillInputPart {
    String type;
    String slot;
    String text;
    String resourceUrl;
    String thumbnailUrl;
    String mimeType;
    String metadataJson;
    String contextScope;
}
