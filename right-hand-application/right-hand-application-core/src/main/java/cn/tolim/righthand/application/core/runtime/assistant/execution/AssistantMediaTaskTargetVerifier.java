package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import java.util.Set;

public interface AssistantMediaTaskTargetVerifier {
    Set<String> supportedToolCodes();

    boolean isTargetPersisted(RightHandRuntimeRun run, RightHandRuntimeRunStep step, Long mediaTaskId);
}
