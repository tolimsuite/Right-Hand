package cn.tolim.righthand.application.core.assistant.artifact.service;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifact;
import cn.tolim.righthand.application.core.assistant.artifact.dto.ArtifactRequests;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import lombok.AllArgsConstructor;
import lombok.Data;

public interface ArtifactAdoptionTarget {
    String targetKind();

    Result adopt(Context context);

    Capability inspect(CapabilityContext context);

    @Data
    @AllArgsConstructor
    class Context {
        private Long userId;
        private RightHandRuntimeArtifact artifact;
        private RightHandAssistantSession session;
        private ArtifactRequests.Adopt request;
    }

    @Data
    @AllArgsConstructor
    class Result {
        private String targetRevision;
        private Object receipt;
    }

    @Data
    @AllArgsConstructor
    class CapabilityContext {
        private Long userId;
        private RightHandRuntimeArtifact artifact;
        private RightHandAssistantSession session;
        private ArtifactRequests.AdoptionCapabilities request;
    }

    @Data
    @AllArgsConstructor
    class Capability {
        private String targetKind;
        private String targetObjectId;
        private String currentTargetRevision;
        private boolean allowed;
        private String reasonCode;
        private String displayName;
        private Object requiredContext;
    }
}
