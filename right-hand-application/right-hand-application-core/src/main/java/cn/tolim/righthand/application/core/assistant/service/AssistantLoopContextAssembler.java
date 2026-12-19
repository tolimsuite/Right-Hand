package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.runtime.assistant.AssistantLoopBinding;
import cn.tolim.righthand.application.core.runtime.assistant.correction.AssistantDecisionCorrectionCandidate;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;

public interface AssistantLoopContextAssembler {
    default Object nativeObservation(
            Long userId,
            RightHandRuntimeRun run,
            cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep step,
            int maxUtf8Bytes) {
        throw new UnsupportedOperationException("NATIVE_OBSERVATION_UNAVAILABLE");
    }

    default com.alibaba.fastjson2.JSONObject catalogForContractRead(
            Long userId, RightHandAssistantSession session, RightHandRuntimeRun run, AssistantLoopBinding binding) {
        throw new UnsupportedOperationException("CONTEXT_CONTRACT_LOOKUP_UNAVAILABLE");
    }

    String assemble(
            Long userId,
            RightHandAssistantSession session,
            RightHandRuntimeRun run,
            AssistantLoopBinding binding,
            long acceptedRunRevision,
            int iteration);

    String assemble(
            Long userId,
            RightHandAssistantSession session,
            RightHandRuntimeRun run,
            AssistantLoopBinding binding,
            long acceptedRunRevision,
            int iteration,
            AssistantDecisionCorrectionCandidate correction);
}
