package cn.tolim.righthand.application.core.assistant.scope;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.source.domain.RightHandAssistantSourceImport;
import cn.tolim.righthand.application.core.assistant.source.service.AssistantDocumentAccess;
import cn.tolim.righthand.support.i18n.Messages;
import jakarta.annotation.Resource;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class DocumentRuntimeScopeAccess implements RuntimeScopeAccess {
    @Resource
    private AssistantDocumentAccess access;

    @Override
    public boolean supports(String kind) {
        return "DOCUMENT".equals(kind);
    }

    @Override
    public ResolvedContextRef resolvePinned(Long userId, AssistantRequests.ContextRef requested) {
        RightHandAssistantSourceImport document =
                access.require(userId, requested.getDocumentId()).document();
        if (!Objects.equals(String.valueOf(document.getVersion()), requested.getVersion())
                || !Objects.equals(document.getContentHash(), requested.getContentHash())) throw stale();
        return resolved(document, requested);
    }

    @Override
    public ResolvedContextRef resolveCurrent(Long userId, AssistantRequests.ContextRef identity) {
        return resolved(access.require(userId, identity.getDocumentId()).document(), identity);
    }

    private ResolvedContextRef resolved(
            RightHandAssistantSourceImport document, AssistantRequests.ContextRef identity) {
        if (identity.getSelection() != null
                || identity.getScriptId() != null
                || identity.getWorkspaceId() != null
                || identity.getObjectId() != null
                || identity.getEntityId() != null
                || identity.getEpisodeId() != null) throw stale();
        AssistantRequests.ContextRef ref = new AssistantRequests.ContextRef();
        ref.setKind("DOCUMENT");
        ref.setDocumentId(document.getId());
        ref.setDocumentSessionId(document.getSessionId());
        ref.setProjectId(document.getProjectId() == 0 ? null : document.getProjectId());
        ref.setVersion(String.valueOf(document.getVersion()));
        ref.setContentHash(document.getContentHash());
        ref.setReason(identity.getReason());
        return new ResolvedContextRef(ref, document.getSourceRevision(), "READ");
    }

    private AssistantServiceException stale() {
        return new AssistantServiceException(
                409,
                "ASSISTANT_CONTEXT_STALE",
                Messages.get("error.application_core.assistant.scope.document_runtime_scope_access.1"),
                "DOCUMENT_SOURCE_CHANGED");
    }
}
