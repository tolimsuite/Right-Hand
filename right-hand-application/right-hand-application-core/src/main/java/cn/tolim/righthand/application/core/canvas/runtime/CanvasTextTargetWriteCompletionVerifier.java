package cn.tolim.righthand.application.core.canvas.runtime;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.Workspace;
import cn.tolim.righthand.application.core.canvas.mapper.CanvasMapper;
import cn.tolim.righthand.application.core.canvas.service.CanvasAccessService;
import cn.tolim.righthand.application.core.runtime.assistant.execution.AssistantTargetWriteCompletionVerifier;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class CanvasTextTargetWriteCompletionVerifier implements AssistantTargetWriteCompletionVerifier {
    private final CanvasAssistantTargetEffectProjector projector;
    private final CanvasAccessService accessService;
    private final CanvasMapper canvasMapper;
    private final CanvasCompletionWriteProgression progression;

    @Override
    public Set<String> supportedToolCodes() {
        var codes = new java.util.LinkedHashSet<>(CanvasAssistantTargetEffectProjector.creationToolCodes());
        codes.add(CanvasAssistantToolProvider.NODE_PATCH);
        return Set.copyOf(codes);
    }

    @Override
    public void requireCurrentWrite(VerifiedRuntimeToolEffect effect) {
        var projection = projector.project(effect);
        var target = projection.resultTargetRef();
        if (!Set.of("CREATED", "UPDATED").contains(projection.effectKind())
                || target == null
                || !"FREE_CANVAS".equals(target.getKind())) invalid();
        Long workspaceId = Long.valueOf(target.getWorkspaceId());
        Workspace authorized = accessService.requireWorkspace(workspaceId, effect.userId(), "OWNER", "EDITOR");
        Workspace workspace = canvasMapper.selectWorkspaceForUpdate(workspaceId);
        CanvasObject node = canvasMapper.selectCanvasObjectForUpdate(workspaceId, target.getObjectId());
        if (workspace == null
                || !Objects.equals(workspace.getProjectId(), authorized.getProjectId())
                || !Objects.equals(String.valueOf(workspace.getProjectId()), target.getProjectId())
                || node == null
                || !Objects.equals(node.getDeleted(), 0)
                || !"NODE".equals(node.getObjectType())) invalid();
        progression.requireCurrent(effect, target, node);
        JSONObject content = JSON.parseObject(node.getContentJson());
        if (content == null) invalid();
        boolean textNode = "TEXT".equals(content.getString("nodeType"));
        if (!textNode
                && !CanvasAssistantTargetEffectProjector.creationToolCodes().contains(effect.toolCode())) invalid();
        Object body = content.get(textNode ? "textContent" : "prompt");
        if (!(body instanceof String) || textNode && ((String) body).isBlank()) invalid();
    }

    private static void invalid() {
        throw new ServiceException("COMPLETION_TARGET_EVIDENCE_INVALID");
    }
}
