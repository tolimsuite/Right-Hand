package cn.tolim.righthand.application.core.assistant.source.service;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceRevision;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeSourceRevisionMapper;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.service.AssistantCoreService;
import cn.tolim.righthand.application.core.assistant.source.domain.RightHandAssistantSourceImport;
import cn.tolim.righthand.application.core.assistant.source.mapper.RightHandAssistantSourceImportMapper;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import jakarta.annotation.Resource;
import java.util.Objects;
import org.springframework.context.annotation.Lazy;
import org.springframework.stereotype.Component;

@Component
public class AssistantDocumentAccess {
    @Resource
    private RightHandAssistantSourceImportMapper documents;

    @Resource
    private RightHandRuntimeSourceRevisionMapper revisions;

    @Lazy
    @Resource
    private AssistantCoreService core;

    public Snapshot require(Long userId, Long documentId) {
        if (userId == null || userId < 1 || documentId == null || documentId < 1) throw invalid();
        RightHandAssistantSourceImport document = documents
                .selectList(Wrappers.<RightHandAssistantSourceImport>lambdaQuery()
                        .select(
                                RightHandAssistantSourceImport::getId,
                                RightHandAssistantSourceImport::getUserId,
                                RightHandAssistantSourceImport::getSessionId,
                                RightHandAssistantSourceImport::getProjectId,
                                RightHandAssistantSourceImport::getStatus,
                                RightHandAssistantSourceImport::getVersion,
                                RightHandAssistantSourceImport::getSourceRevisionId,
                                RightHandAssistantSourceImport::getSourceRevision,
                                RightHandAssistantSourceImport::getContentHash,
                                RightHandAssistantSourceImport::getCharCount,
                                RightHandAssistantSourceImport::getWordCount)
                        .eq(RightHandAssistantSourceImport::getId, documentId)
                        .eq(RightHandAssistantSourceImport::getUserId, userId)
                        .eq(RightHandAssistantSourceImport::getDelFlag, "0")
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (document == null || !"FINALIZED".equals(document.getStatus())) throw invalid();
        core.authorizeSession(userId, document.getSessionId(), false);
        RightHandRuntimeSourceRevision revision = revisions.selectAuthorized(userId, document.getSourceRevisionId());
        String scope =
                SecureUtil.sha256("DOCUMENT|" + userId + "|" + document.getSessionId() + "|" + document.getProjectId());
        if (revision == null
                || !"ACTIVE".equals(revision.getStatus())
                || !"DOCUMENT".equals(revision.getSourceKind())
                || !Objects.equals(revision.getSourceObjectId(), String.valueOf(documentId))
                || !Objects.equals(revision.getSourceRevision(), document.getSourceRevision())
                || !Objects.equals(revision.getContentHash(), document.getContentHash())
                || !Objects.equals(revision.getAccessScopeDigest(), scope)
                || !Objects.equals(revision.getCharCount(), document.getCharCount())) throw invalid();
        return new Snapshot(document, revision);
    }

    private AssistantServiceException invalid() {
        return new AssistantServiceException(
                409,
                "DOCUMENT_SOURCE_UNAVAILABLE",
                Messages.get("error.application_core.assistant.source.service.assistant_document_access.1"),
                null);
    }

    public record Snapshot(RightHandAssistantSourceImport document, RightHandRuntimeSourceRevision revision) {}
}
