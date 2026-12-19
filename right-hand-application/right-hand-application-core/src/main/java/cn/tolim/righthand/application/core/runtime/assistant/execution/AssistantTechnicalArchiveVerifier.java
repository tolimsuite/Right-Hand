package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifact;

public interface AssistantTechnicalArchiveVerifier {
    String artifactType();

    void requireArchived(RightHandRuntimeArtifact artifact);
}
