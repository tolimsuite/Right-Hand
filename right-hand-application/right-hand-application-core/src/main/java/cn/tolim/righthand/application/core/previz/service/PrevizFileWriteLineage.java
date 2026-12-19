package cn.tolim.righthand.application.core.previz.service;

import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.previz.workspace.PrevizWorkspaceFiles;
import cn.tolim.righthand.application.core.runtime.assistant.execution.AssistantCompletedToolScopeVerifier;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import com.alibaba.fastjson2.*;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.io.IOException;
import java.util.*;
import org.springframework.beans.factory.annotation.Autowired;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public final class PrevizFileWriteLineage {
    @Autowired
    private RightHandRuntimeRunMapper runs;

    @Autowired
    private RightHandRuntimeRunStepMapper steps;

    @Autowired
    private AssistantCompletedToolScopeVerifier completed;

    @Autowired
    private PrevizWorkspaceFiles files;

    @Autowired
    private org.springframework.beans.factory.ObjectProvider<PrevizFileWriteCompletionVerifier> writeProvider;

    public String verifiedSuccessorVersion(VerifiedRuntimeToolEffect original, String project, String version)
            throws IOException {
        var writes = writeProvider.getObject();
        var run = runs.selectById(original.runId());
        if (run == null || !Objects.equals(run.getUserId(), original.userId())) return null;
        var candidates = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                .eq(RightHandRuntimeRunStep::getRunId, original.runId())
                .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                .eq(RightHandRuntimeRunStep::getStatus, "SUCCEEDED")
                .in(RightHandRuntimeRunStep::getToolCode, writes.supportedToolCodes())
                .gt(RightHandRuntimeRunStep::getId, original.stepId())
                .orderByAsc(RightHandRuntimeRunStep::getId)
                .last("LIMIT 257"));
        if (candidates.size() > 256) return null;
        String reached = version;
        for (var step : candidates) {
            var proof = completed.require(original.userId(), run, step);
            JSONObject input = JSON.parseObject(
                    proof.preparedPayloadJson() == null ? proof.argumentsJson() : proof.preparedPayloadJson());
            if (!Objects.equals(reached, input.getString("expectedVersion"))) continue;
            writes.requirePersistedWrite(proof);
            JSONObject output = JSON.parseObject(proof.outputJson());
            if (!project.equals(output.getString("projectId"))) return null;
            reached = output.getString("workspaceVersion");
        }
        return Objects.equals(reached, version) ? null : reached;
    }
}
