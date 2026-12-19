package cn.tolim.righthand.application.core.runtime.assistant.execution;

import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.util.List;

record AssistantPlanExecutionDecision(
        String protocolVersion,
        String decisionId,
        long observedRunRevision,
        long observedPlanRevision,
        String action,
        String invocationId,
        String stableStepId,
        int attemptNo,
        String operationKind,
        String bindingCode,
        String bindingVersion,
        Long skillVersionId,
        String packageDigest,
        JSONObject arguments,
        List<String> inputArtifactRefs,
        JSONArray expectedContextRevisions,
        String canonicalPayloadJson) {
    boolean isTool() {
        return "TOOL".equals(action);
    }

    boolean isSkill() {
        return "SKILL".equals(action);
    }
}
