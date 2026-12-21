package cn.tolim.righthand.application.core.assistant.scope;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import java.util.List;
import java.util.Map;
import org.springframework.beans.factory.annotation.Value;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Component;

@Component
public class AssistantContextLimits {
    private static final int ABSOLUTE_MAX_REFERENCES = 1_000;
    private static final int ABSOLUTE_MAX_CONTEXT_BYTES = 4 * 1024 * 1024;

    private final int maxReferences;
    private final int maxContextBytes;

    public AssistantContextLimits(
            @Value("${assistant.context.max-reference-count:100}") int maxReferences,
            @Value("${assistant.context.max-bytes:256000}") int maxContextBytes) {
        if (maxReferences < 1
                || maxReferences > ABSOLUTE_MAX_REFERENCES
                || maxContextBytes < 1
                || maxContextBytes > ABSOLUTE_MAX_CONTEXT_BYTES) {
            throw new IllegalStateException("Assistant context limits are invalid");
        }
        this.maxReferences = maxReferences;
        this.maxContextBytes = maxContextBytes;
    }

    public int maxReferences() {
        return maxReferences;
    }

    public int maxContextBytes() {
        return maxContextBytes;
    }

    public void checkRawRequestBudget(List<AssistantRequests.ContextRef> references) {
        checkRawRequestBudget(references == null ? 0 : references.size());
    }

    public void checkRawRequestBudget(int actual) {
        checkReferenceCount(actual, maxReferences, false);
    }

    public void checkResolvedBudget(List<ResolvedContextRef> references) {
        checkResolvedCount(references == null ? 0 : references.size());
    }

    public void checkResolvedIdentityBudget(List<AssistantRequests.ContextRef> references) {
        checkResolvedCount(references == null ? 0 : references.size());
    }

    private void checkResolvedCount(int actual) {
        checkReferenceCount(actual, maxReferences + 1, true);
    }

    private void checkReferenceCount(int actual, int maximum, boolean implicitWorkspaceAllowance) {
        if (actual < 0) {
            throw new IllegalArgumentException("Assistant reference count must not be negative");
        }
        if (actual > maximum) {
            throw new AssistantServiceException(
                    HttpStatus.UNPROCESSABLE_ENTITY.value(),
                    "ASSISTANT_CONTEXT_REFERENCE_LIMIT",
                    Messages.get("error.application_core.assistant.scope.assistant_context_limits.1"),
                    Map.of(
                            "actual",
                            actual,
                            "maxReferences",
                            maxReferences,
                            "implicitWorkspaceAllowance",
                            implicitWorkspaceAllowance ? 1 : 0));
        }
    }
}
