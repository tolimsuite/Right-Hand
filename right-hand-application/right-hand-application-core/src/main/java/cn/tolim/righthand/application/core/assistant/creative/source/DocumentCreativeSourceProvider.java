package cn.tolim.righthand.application.core.assistant.creative.source;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceChunk;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceRevision;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeSourceChunkMapper;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.source.service.AssistantDocumentAccess;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONObject;
import jakarta.annotation.Resource;
import java.io.IOException;
import java.io.Reader;
import java.util.ArrayDeque;
import java.util.List;
import java.util.Objects;
import org.springframework.stereotype.Component;

@Component
public class DocumentCreativeSourceProvider implements CreativeSourceProvider {
    @Resource
    private AssistantDocumentAccess access;

    @Resource
    private RightHandRuntimeSourceChunkMapper chunks;

    @Override
    public String sourceKind() {
        return "DOCUMENT";
    }

    @Override
    public AuthorizedSource authorize(Long userId, String sourceObjectId, String requestedRevision) {
        Long documentId;
        try {
            documentId = Long.valueOf(sourceObjectId);
        } catch (RuntimeException invalid) {
            throw new AssistantServiceException(
                    422,
                    "DOCUMENT_ID_INVALID",
                    Messages.get(
                            "error.application_core.assistant.creative.source.document_creative_source_provider.1"),
                    null);
        }
        AssistantDocumentAccess.Snapshot snapshot = access.require(userId, documentId);
        RightHandRuntimeSourceRevision revision = snapshot.revision();
        if (requestedRevision != null
                && !requestedRevision.isBlank()
                && !Objects.equals(requestedRevision, revision.getSourceRevision()))
            throw new AssistantServiceException(
                    409,
                    "DOCUMENT_REVISION_CHANGED",
                    Messages.get(
                            "error.application_core.assistant.creative.source.document_creative_source_provider.2"),
                    null);
        JSONObject locator = new JSONObject();
        locator.put("documentId", sourceObjectId);
        locator.put("sessionId", String.valueOf(snapshot.document().getSessionId()));
        return new AuthorizedSource(
                sourceObjectId,
                revision.getSourceRevision(),
                revision.getAccessScopeDigest(),
                locator.toJSONString(),
                () -> new ChunkReader(userId, revision));
    }

    private final class ChunkReader extends Reader {
        private final Long userId;
        private final RightHandRuntimeSourceRevision revision;
        private final ArrayDeque<RightHandRuntimeSourceChunk> page = new ArrayDeque<>();
        private String pending = "";
        private int offset;
        private int nextIndex;
        private int nextChar;
        private boolean closed;

        private ChunkReader(Long userId, RightHandRuntimeSourceRevision revision) {
            this.userId = userId;
            this.revision = revision;
        }

        @Override
        public int read(char[] target, int start, int length) throws IOException {
            Objects.checkFromIndexSize(start, length, target.length);
            if (closed) throw new IOException("Source reader closed");
            if (length == 0) return 0;
            if (offset == pending.length()) {
                if (nextIndex == revision.getChunkCount()) {
                    if (nextChar != revision.getCharCount()) throw new IOException("Source length changed");
                    return -1;
                }
                if (page.isEmpty()) {
                    List<RightHandRuntimeSourceChunk> rows =
                            chunks.selectAuthorizedPage(userId, revision.getId(), nextIndex - 1, 20);
                    page.addAll(rows);
                }
                RightHandRuntimeSourceChunk value = page.pollFirst();
                if (value == null
                        || !Objects.equals(value.getChunkIndex(), nextIndex)
                        || !Objects.equals(value.getCharStart(), nextChar)
                        || value.getContentText() == null
                        || value.getCharEnd() == null
                        || value.getContentText().length() < 1
                        || value.getContentText().length() > 50_000
                        || value.getCharEnd()
                                != nextChar + value.getContentText().length()
                        || !Objects.equals(SecureUtil.sha256(value.getContentText()), value.getContentHash()))
                    throw new IOException("Source chunk integrity failed");
                nextIndex++;
                nextChar = value.getCharEnd();
                pending = value.getContentText();
                offset = 0;
            }
            int count = Math.min(length, pending.length() - offset);
            pending.getChars(offset, offset + count, target, start);
            offset += count;
            return count;
        }

        @Override
        public void close() {
            closed = true;
            page.clear();
            pending = "";
        }
    }
}
