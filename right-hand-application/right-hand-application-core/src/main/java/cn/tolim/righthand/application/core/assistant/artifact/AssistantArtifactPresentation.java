package cn.tolim.righthand.application.core.assistant.artifact;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifact;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;

public final class AssistantArtifactPresentation {
    public static final String DELIVERABLE = "DELIVERABLE";
    public static final String INTERNAL_STATE = "INTERNAL_STATE";

    private AssistantArtifactPresentation() {}

    public static String role(RightHandRuntimeArtifact artifact) {
        if (artifact == null) return DELIVERABLE;
        JSONObject metadata;
        try {
            metadata = JSON.parseObject(artifact.getMetadataJson());
        } catch (RuntimeException malformed) {
            return DELIVERABLE;
        }
        if (metadata == null) return DELIVERABLE;
        if (metadata.containsKey("presentationRole"))
            return INTERNAL_STATE.equals(metadata.get("presentationRole")) ? INTERNAL_STATE : DELIVERABLE;
        if ("CREATIVE_TEXT".equals(artifact.getArtifactType())
                && "story-workspace/v2".equals(artifact.getSchemaVersion())
                && "STORY_WORKSPACE".equals(metadata.get("kind"))) return INTERNAL_STATE;
        return DELIVERABLE;
    }
}
