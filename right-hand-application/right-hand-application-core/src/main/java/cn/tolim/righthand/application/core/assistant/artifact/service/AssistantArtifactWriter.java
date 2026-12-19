package cn.tolim.righthand.application.core.assistant.artifact.service;

import cn.tolim.righthand.application.core.assistant.artifact.dto.ArtifactWriteRequests;
import cn.tolim.righthand.application.core.assistant.artifact.vo.ArtifactRef;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;

public interface AssistantArtifactWriter {
    ArtifactRef createCandidate(
            ArtifactWriteRequests.CreateCandidate request, RuntimeLease runLease, RuntimeLease stepLease);

    ArtifactRef appendChunk(ArtifactWriteRequests.AppendChunk request, RuntimeLease runLease, RuntimeLease stepLease);

    ArtifactRef finalizeCandidate(
            ArtifactWriteRequests.FinalizeCandidate request, RuntimeLease runLease, RuntimeLease stepLease);

    ArtifactRef finalizeMediaCandidate(
            ArtifactWriteRequests.FinalizeMediaCandidate request, RuntimeLease runLease, RuntimeLease stepLease);
}
