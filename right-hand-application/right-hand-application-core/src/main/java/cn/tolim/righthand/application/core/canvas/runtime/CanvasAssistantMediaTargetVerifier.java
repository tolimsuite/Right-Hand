package cn.tolim.righthand.application.core.canvas.runtime;

import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasGenerationService;
import cn.tolim.righthand.application.core.runtime.assistant.execution.AssistantMediaTaskTargetVerifier;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CanvasAssistantMediaTargetVerifier implements AssistantMediaTaskTargetVerifier {
    private final CanvasGenerationService generation;
    private final CanvasAssistantMediaBindingVerifier bindings;
    private final CanvasMapper canvas;

    @Override
    public Set<String> supportedToolCodes() {
        return CanvasAssistantMediaToolProvider.CODES;
    }

    @Override
    public boolean isTargetPersisted(RightHandRuntimeRun run, RightHandRuntimeRunStep step, Long taskId) {
        var proof = bindings.require(run.getUserId(), run, step, taskId, false);
        if (proof.binding().getTaskId() == null) return false;
        generation.taskDetail(proof.target().workspaceId(), taskId, run.getUserId());
        proof = bindings.require(run.getUserId(), run, step, taskId, false);
        if (!"SUCCEEDED".equals(proof.binding().getStatus())) return false;
        var results = canvas.selectMediaResultsByTaskIds(List.of(taskId));
        if (results == null || results.isEmpty()) return false;
        String mediaType = proof.binding().getMediaType();
        return results.stream()
                .allMatch(result -> Objects.equals(mediaType, result.get("mediaType"))
                        && result.get("ossUrl") instanceof String url
                        && !url.isBlank());
    }
}
