package cn.tolim.righthand.application.core.runtime.assistant.execution;

import cn.tolim.righthand.application.core.assistant.service.AssistantToolReceiptProjector;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.nio.charset.StandardCharsets;
import java.util.List;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class AssistantToolReceiptContextService {
    private static final int MAX_RECEIPT_BYTES = 8192;
    private final AssistantCompletedToolScopeVerifier completedTools;

    @Autowired(required = false)
    private List<AssistantToolReceiptProjector> projectors = List.of();

    public JSONObject project(Long userId, RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        var proof = completedTools.require(userId, run, step);
        if (proof.outputArtifactRefs() == null || !proof.outputArtifactRefs().isEmpty()) invalid();
        var matches = projectors.stream()
                .filter(projector -> projector.supportedToolCodes().contains(proof.toolCode()))
                .toList();
        if (matches.size() != 1) invalid();
        JSONObject projected = matches.get(0).projectCurrentReceipt(proof);
        if (projected == null || projected.isEmpty()) invalid();
        String json = projected.toJSONString();
        if (json.getBytes(StandardCharsets.UTF_8).length > MAX_RECEIPT_BYTES) invalid();
        return JSON.parseObject(json);
    }

    public JSONObject projectRetained(Long userId, RightHandRuntimeRun run, RightHandRuntimeRunStep step) {
        if (!completedTools.belongsToCurrentContext(userId, run, step)) return null;
        return project(userId, run, step);
    }

    private static void invalid() {
        throw new ServiceException("ASSISTANT_RESULT_RECEIPT_INVALID");
    }
}
