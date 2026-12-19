package cn.tolim.righthand.application.core.canvas.runtime;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.CanvasObject;
import cn.tolim.righthand.application.core.canvas.domain.CanvasEntities.NodeResultSelection;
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
public class CanvasMediaAdoptionCompletionVerifier implements AssistantTargetWriteCompletionVerifier {
    private final CanvasAssistantTargetEffectProjector projector;
    private final CanvasAccessService accessService;
    private final CanvasMapper canvasMapper;
    private final CanvasCompletionWriteProgression progression;

    @Override
    public Set<String> supportedToolCodes() {
        return Set.of(CanvasAssistantToolProvider.ADOPT);
    }

    @Override
    public void requireCurrentWrite(VerifiedRuntimeToolEffect effect) {
        if (effect == null || !CanvasAssistantToolProvider.ADOPT.equals(effect.toolCode())) invalid();
        var projection = projector.project(effect);
        var target = projection.resultTargetRef();
        if (!"ADOPTED".equals(projection.effectKind()) || target == null || !"FREE_CANVAS".equals(target.getKind()))
            invalid();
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
        JSONObject output = JSON.parseObject(effect.outputJson());
        JSONObject arguments = JSON.parseObject(effect.argumentsJson());
        NodeResultSelection selection = canvasMapper.selectNodeResultSelection(workspaceId, target.getObjectId());
        if (output == null
                || arguments == null
                || selection == null
                || !Objects.equals(selection.getProjectId(), workspace.getProjectId())
                || !Objects.equals(selection.getWorkspaceId(), workspaceId)
                || !Objects.equals(selection.getObjectId(), target.getObjectId())
                || !Objects.equals(selection.getResultId(), arguments.getLong("resultId"))
                || !Objects.equals(selection.getResultId(), output.getLong("resultId"))
                || !Objects.equals(selection.getTaskId(), output.getLong("taskId"))
                || !Objects.equals(selection.getSelectionVersion(), output.getLong("selectionVersion"))
                || !CanvasArtifactCandidateServiceImpl.eligibleInputVersion(
                        selection.getInputObjectVersion(), node.getObjectVersion())) invalid();
    }

    private static void invalid() {
        throw new ServiceException("COMPLETION_TARGET_EVIDENCE_INVALID");
    }
}
