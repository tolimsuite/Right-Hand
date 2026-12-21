package cn.tolim.righthand.application.core.previz.service;

import cn.tolim.righthand.application.core.assistant.service.AssistantExecutionMediaAdapter;
import cn.tolim.righthand.application.core.media.dto.MediaTextGenerateRequest;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.*;
import lombok.RequiredArgsConstructor;
import org.springframework.boot.autoconfigure.condition.ConditionalOnProperty;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
@ConditionalOnProperty(prefix = "right-hand.previz.runtime", name = "enabled", havingValue = "true")
public final class PrevizPreviewMediaAdapter implements AssistantExecutionMediaAdapter {
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimeRunStepMapper steps;
    private final PrevizImageReferenceAdapter images;
    private final PrevizProjectService projects;

    @Override
    public List<MediaTextGenerateRequest.TextContentPart> adapt(
            Long actor, JSONObject context, Set<String> modalities) {
        JSONObject runInfo = context.getJSONObject("run");
        if (runInfo == null || !"PREVIZ_3DBOX".equals(runInfo.getString("moduleCode"))) return List.of();
        Long runId = runInfo.getLong("runId");
        var run = runId == null ? null : runs.selectById(runId);
        if (run == null || !Objects.equals(actor, run.getUserId()) || !"0".equals(run.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_preview_media_adapter.1"));
        var refs = context.getJSONObject("executionContext")
                .getJSONObject("manifest")
                .getJSONArray("refs");
        String project = null;
        for (Object raw : refs)
            if (raw instanceof JSONObject ref && "PREVIZ_PROJECT".equals(ref.getString("kind"))) {
                if (project != null)
                    throw new ServiceException(
                            Messages.get("error.application_core.previz.service.previz_preview_media_adapter.2"));
                project = ref.getJSONObject("canonicalRef").getString("previzProjectId");
            }
        projects.requireWrite(actor, project);
        var successful = steps.selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                .select(RightHandRuntimeRunStep::getId, RightHandRuntimeRunStep::getOutputJson)
                .eq(RightHandRuntimeRunStep::getRunId, runId)
                .in(
                        RightHandRuntimeRunStep::getToolCode,
                        PrevizRuntimeToolProvider.PREVIEW,
                        PrevizRuntimeToolProvider.RENDER_PREVIEW)
                .eq(RightHandRuntimeRunStep::getStatus, "SUCCEEDED")
                .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                .orderByDesc(RightHandRuntimeRunStep::getId)
                .last("LIMIT 4"));
        Collections.reverse(successful);
        var parts = new ArrayList<MediaTextGenerateRequest.TextContentPart>();
        for (var step : successful) {
            JSONObject receipt = JSON.parseObject(step.getOutputJson());
            if (receipt == null || !project.equals(receipt.getString("projectId")))
                throw new ServiceException(
                        Messages.get("error.application_core.previz.service.previz_preview_media_adapter.3"));
            String image = receipt.getString("imageId");
            JSONObject reference = JSONObject.of("previzProjectId", project, "objectId", image, "contentHash", image);
            parts.addAll(images.adapt(actor, reference, modalities));
        }
        return List.copyOf(parts);
    }
}
