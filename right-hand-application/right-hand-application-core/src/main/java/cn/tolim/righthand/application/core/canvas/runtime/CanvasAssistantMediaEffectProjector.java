package cn.tolim.righthand.application.core.canvas.runtime;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.effect.AssistantRuntimeToolEffectProjector;
import cn.tolim.righthand.application.core.assistant.effect.AssistantTargetEffectProjection;
import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.assistant.vo.AssistantTargetViews;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import java.util.List;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CanvasAssistantMediaEffectProjector implements AssistantRuntimeToolEffectProjector {
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeRunStepMapper steps;
    private final CanvasAssistantMediaBindingVerifier bindings;

    @Override
    public Set<String> supportedToolCodes() {
        return CanvasAssistantMediaToolProvider.CODES;
    }

    @Override
    public AssistantTargetEffectProjection project(VerifiedRuntimeToolEffect effect) {
        if (effect == null || !supportedToolCodes().contains(effect.toolCode())) invalid();
        var output = JSON.parseObject(effect.outputJson());
        var run = runs.selectById(effect.runId());
        var step = steps.selectById(effect.stepId());
        if (step == null
                || !"SUCCEEDED".equals(step.getStatus())
                || output == null
                || !"FINALIZED".equals(output.getString("status"))
                || !Objects.equals(output.getLong("mediaTaskId"), step.getMediaTaskId())) invalid();
        var proof = bindings.requireHistoricalCompleted(effect.userId(), run, step, step.getMediaTaskId());
        if (!"SUCCEEDED".equals(proof.binding().getStatus())
                || !Objects.equals(proof.contextManifestJson(), effect.contextManifestJson())) invalid();
        var artifacts = output.getJSONArray("artifacts");
        if (artifacts == null || artifacts.isEmpty()) invalid();
        List<String> refs = artifacts.stream()
                .map(value -> {
                    var row = JSON.parseObject(JSON.toJSONString(value));
                    if (!"FINALIZED".equals(row.getString("status"))
                            || row.getString("ref") == null
                            || !row.getString("ref").startsWith("artifact:")) invalid();
                    return row.getString("ref");
                })
                .toList();
        if (!Objects.equals(refs, effect.outputArtifactRefs())) invalid();
        var target = new AssistantTargetViews.TargetRef();
        target.setKind("FREE_CANVAS");
        target.setProjectId(String.valueOf(proof.target().projectId()));
        target.setWorkspaceId(String.valueOf(proof.target().workspaceId()));
        target.setObjectId(proof.target().objectId());
        target.setVersion(String.valueOf(proof.target().objectVersion()));
        var identity = new AssistantRequests.ContextRef();
        identity.setKind("FREE_CANVAS");
        identity.setProjectId(proof.target().projectId());
        identity.setWorkspaceId(proof.target().workspaceId());
        identity.setObjectId(proof.target().objectId());
        return new AssistantTargetEffectProjection("OBSERVED", target, identity);
    }

    private static void invalid() {
        throw new ServiceException(
                        Messages.get("error.application_core.canvas.runtime.canvas_assistant_media_effect_projector.1"))
                .setDetailMessage("CANVAS_MEDIA_EFFECT_INVALID");
    }
}
