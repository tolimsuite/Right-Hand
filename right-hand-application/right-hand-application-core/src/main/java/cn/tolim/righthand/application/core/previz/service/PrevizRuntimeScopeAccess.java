package cn.tolim.righthand.application.core.previz.service;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.scope.ResolvedContextRef;
import cn.tolim.righthand.application.core.assistant.scope.RuntimeScopeAccess;
import cn.tolim.righthand.application.core.previz.workspace.PrevizSourceStore;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public final class PrevizRuntimeScopeAccess implements RuntimeScopeAccess {
    private final PrevizProjectService projects;
    private final PrevizSourceStore sources;

    @Override
    public boolean supports(String kind) {
        return "PREVIZ_PROJECT".equals(kind);
    }

    @Override
    public ResolvedContextRef resolvePinned(Long actor, AssistantRequests.ContextRef ref) {
        return resolve(actor, ref, true);
    }

    @Override
    public ResolvedContextRef resolveCurrent(Long actor, AssistantRequests.ContextRef ref) {
        return resolve(actor, ref, false);
    }

    private ResolvedContextRef resolve(Long actor, AssistantRequests.ContextRef ref, boolean pinned) {
        if (ref == null
                || !supports(ref.getKind())
                || ref.getPrevizProjectId() == null
                || !ref.getPrevizProjectId().matches("[A-Za-z0-9_-]{1,100}")
                || ref.getWorkspaceId() != null
                || ref.getProjectId() != null
                || ref.getResourceId() != null
                || ref.getObjectId() != null
                || ref.getVersion() != null
                || ref.getEpisodeId() != null
                || ref.getEntityId() != null
                || ref.getEntityType() != null
                || ref.getScriptId() != null
                || ref.getDocumentId() != null
                || ref.getDocumentSessionId() != null
                || ref.getContentHash() != null
                || ref.getSelection() != null)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_runtime_scope_access.1"));
        projects.requireWritableScope(actor, ref.getPrevizProjectId());
        try {
            String current = pinned ? ref.getSourceVersion() : sources.currentVersion(actor, ref.getPrevizProjectId());
            if (current != null) sources.read(actor, ref.getPrevizProjectId(), current);
            AssistantRequests.ContextRef result = new AssistantRequests.ContextRef();
            result.setKind("PREVIZ_PROJECT");
            result.setPrevizProjectId(ref.getPrevizProjectId());
            result.setSourceVersion(current);
            return new ResolvedContextRef(
                    result,
                    "previz:" + ref.getPrevizProjectId() + ":" + (current == null ? "empty" : current),
                    "WRITE");
        } catch (IOException invalid) {
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_runtime_scope_access.2"));
        }
    }
}
