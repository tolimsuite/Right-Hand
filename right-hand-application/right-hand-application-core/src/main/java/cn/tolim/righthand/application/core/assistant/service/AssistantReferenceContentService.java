package cn.tolim.righthand.application.core.assistant.service;

import cn.tolim.righthand.application.core.assistant.dto.AssistantRequests;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.scope.AssistantContextLimits;
import cn.tolim.righthand.application.core.assistant.scope.ResolvedContextRef;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
public class AssistantReferenceContentService {
    private final AssistantContextLimits contextLimits;
    private final List<AssistantContextReferenceProjector> projectors;

    public AssistantReferenceContentService(
            AssistantContextLimits contextLimits, List<AssistantContextReferenceProjector> projectors) {
        this.contextLimits = contextLimits;
        this.projectors = projectors == null ? List.of() : List.copyOf(projectors);
    }

    public JSONArray project(
            Long userId, List<AssistantRequests.ContextRef> rawReferences, List<ResolvedContextRef> references) {
        JSONArray result = new JSONArray();
        if (rawReferences == null || references == null || rawReferences.size() != references.size()) {
            throw invalid("ASSISTANT_CONTEXT_REFERENCE_INVALID", "RESOLVED_REFERENCE_MISSING");
        }
        contextLimits.checkResolvedBudget(references);
        for (int ordinal = 0; ordinal < references.size(); ordinal++) {
            ResolvedContextRef reference = references.get(ordinal);
            if (reference == null
                    || reference.contextRef() == null
                    || !Objects.equals(rawReferences.get(ordinal), reference.contextRef())) {
                throw invalid("ASSISTANT_CONTEXT_REFERENCE_INVALID", ordinal);
            }
            List<AssistantContextReferenceProjector> matching = projectors.stream()
                    .filter(projector ->
                            projector.supports(reference.contextRef().getKind()))
                    .toList();
            if (matching.size() > 1) {
                throw invalid(
                        "ASSISTANT_CONTEXT_PROJECTOR_AMBIGUOUS",
                        reference.contextRef().getKind());
            }
            if (matching.isEmpty()) continue;
            JSONObject projected = matching.get(0).project(userId, reference, ordinal);
            if (projected == null) continue;
            result.add(projected);
            int projectedBytes = result.toJSONString().getBytes(StandardCharsets.UTF_8).length;
            if (projectedBytes > contextLimits.maxContextBytes()) {
                throw invalid(
                        "ASSISTANT_CONTEXT_TOO_LARGE",
                        Map.of(
                                "actualBytes",
                                projectedBytes,
                                "maxBytes",
                                contextLimits.maxContextBytes(),
                                "overflowPolicy",
                                "REJECT"));
            }
        }
        return result;
    }

    public boolean matchesPinnedReferenceContext(String approvedManifestJson, String currentManifestJson) {
        return AssistantReferenceContextFence.matchesPinnedManifest(approvedManifestJson, currentManifestJson);
    }

    public boolean matchesExpectedContextRevisions(JSONArray observed, String currentManifestJson) {
        return AssistantReferenceContextFence.matchesExpectedRevisions(observed, currentManifestJson);
    }

    private AssistantServiceException invalid(String code, Object details) {
        return new AssistantServiceException(
                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                code,
                Messages.get("error.application_core.assistant.service.assistant_reference_content_service.1"),
                details);
    }
}
