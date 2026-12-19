package cn.tolim.righthand.application.core.previz.service;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.assistant.service.AssistantToolReceiptProjector;
import com.alibaba.fastjson2.*;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public final class PrevizFileReceiptProjector implements AssistantToolReceiptProjector {
    private final PrevizFileWriteCompletionVerifier writes;

    @Override
    public Set<String> supportedToolCodes() {
        return writes.supportedToolCodes();
    }

    @Override
    public JSONObject projectCurrentReceipt(VerifiedRuntimeToolEffect effect) {
        writes.requirePersistedWrite(effect);
        JSONObject output = JSON.parseObject(effect.outputJson());
        JSONArray paths = new JSONArray();
        int total;
        if (PrevizFileToolProvider.COPY.equals(effect.toolCode())) {
            JSONArray saved = output.getJSONArray("succeeded");
            total = saved.size();
            for (Object item : saved) {
                String path = ((JSONObject) item).getString("path");
                paths.add(path);
                if (JSON.toJSONBytes(paths).length > 6000) {
                    paths.remove(paths.size() - 1);
                    break;
                }
            }
        } else {
            JSONObject input = JSON.parseObject(
                    effect.preparedPayloadJson() == null ? effect.argumentsJson() : effect.preparedPayloadJson());
            paths.add(input.getString("path"));
            total = 1;
        }
        return JSONObject.of(
                "kind",
                "PREVIZ_WORKSPACE_FILES",
                "projectId",
                output.getString("projectId"),
                "workspaceVersion",
                output.getString("workspaceVersion"),
                "paths",
                paths,
                "fileCount",
                total,
                "pathsTruncated",
                paths.size() < total);
    }
}
