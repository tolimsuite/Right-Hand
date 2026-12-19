package cn.tolim.righthand.application.core.runtime.assistant.replan;

public interface RuntimeReplanCancellationAuthorizationPort {
    ReplanCancellationIdentity lockAndVerify(ReplanCancellationAuthorizationRequest request);

    record ReplanCancellationAuthorizationRequest(
            Long runId,
            Long sessionId,
            Long userId,
            String leaseOwner,
            Long expectedRunFencingToken,
            Long intentId,
            Long intentStateRevision,
            Long commandId) {}

    record ReplanCancellationIdentity(
            Long runId,
            Long sessionId,
            Long intentId,
            Long intentStateRevision,
            Long commandId,
            String contextDigest) {}
}
