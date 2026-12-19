package cn.tolim.righthand.application.core.canvas.runtime;

import cn.tolim.righthand.application.core.runtime.assistant.admission.RuntimeOperationSubmissionClaim;
import java.util.List;

public interface CanvasArtifactCandidateService {
    List<Candidate> list(RuntimeScopeAccess.Scope scope);

    Adoption replay(RuntimeScopeAccess.Scope scope, Long resultId, String invocationId);

    Adoption adopt(
            RuntimeScopeAccess.Scope scope,
            Long resultId,
            String invocationId,
            RuntimeOperationSubmissionClaim submissionClaim);

    record Candidate(
            String artifactRef,
            Long resultId,
            Long taskId,
            String mediaType,
            String mimeType,
            Long resourceId,
            Long inputObjectVersion) {}

    record Adoption(
            String artifactRef,
            Long resultId,
            Long taskId,
            String objectId,
            Long previousObjectVersion,
            Long objectVersion,
            Long selectionVersion,
            Long workspaceRevision,
            Long eventSeq,
            String operationId) {}
}
