package cn.tolim.righthand.application.core.previz.service;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import java.io.IOException;
import lombok.RequiredArgsConstructor;
import org.springframework.beans.factory.ObjectProvider;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class PrevizArtifactService {
    private final PrevizProjectService projects;
    private final RightHandRuntimeRunStepMapper steps;
    private final ObjectProvider<PrevizLocalBuildService> workers;
    private final cn.tolim.righthand.application.core.previz.mapper.PrevizArtifactMapper approvals;

    public JSONObject previewReceipt(Long actor, String projectId, Long stepId) {
        projects.requireRead(actor, projectId);
        var step = steps.selectById(stepId);
        if (step == null
                || !"0".equals(step.getDelFlag())
                || !"SUCCEEDED".equals(step.getStatus())
                || !java.util.Set.of(PrevizRuntimeToolProvider.PREVIEW, PrevizRuntimeToolProvider.RENDER_PREVIEW)
                        .contains(step.getToolCode()))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.1"));
        JSONObject receipt = JSON.parseObject(step.getOutputJson());
        if (receipt == null || !projectId.equals(receipt.getString("projectId")))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.2"));
        JSONObject result = new JSONObject();
        for (String key : java.util.List.of(
                "projectId",
                "buildStepId",
                "imageId",
                "sha256",
                "width",
                "height",
                "cameraId",
                "view",
                "actualTime",
                "requestedTime",
                "animationIndex",
                "inspection",
                "addedPreviewLight",
                "visualReviewed",
                "reviewScope")) if (receipt.containsKey(key)) result.put(key, receipt.get(key));
        return result;
    }

    public JSONObject manifest(Long actor, String projectId, Long stepId) {
        projects.requireRead(actor, projectId);
        var step = stepId == null ? null : steps.selectById(stepId);
        if (step == null
                || !"0".equals(step.getDelFlag())
                || !"SUCCEEDED".equals(step.getStatus())
                || !PrevizRuntimeToolProvider.isBuild(step.getToolCode()))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.3"));
        JSONObject receipt = JSON.parseObject(step.getOutputJson());
        if (receipt == null
                || !projectId.equals(receipt.getString("projectId"))
                || !"BUILT".equals(receipt.getString("state")))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.4"));
        JSONObject result = new JSONObject();
        for (String key : java.util.List.of(
                "engine",
                "sceneId",
                "sourceVersionId",
                "artifact",
                "nativeArtifacts",
                "warnings",
                "previewSettings",
                "editorVersion")) if (receipt.containsKey(key)) result.put(key, receipt.get(key));
        result.put("runtimeStepId", String.valueOf(stepId));
        result.put("projectId", projectId);
        result.put("runtimeRunId", String.valueOf(step.getRunId()));
        addApprovedEntry(result, stepId, step.getRunId());
        return result;
    }

    public PrevizLocalBuildService.NativeFile nativeFile(Long actor, String projectId, Long stepId) throws IOException {
        projects.requireRead(actor, projectId);
        var step = stepId == null ? null : steps.selectById(stepId);
        if (step == null
                || !"0".equals(step.getDelFlag())
                || !"SUCCEEDED".equals(step.getStatus())
                || !PrevizRuntimeToolProvider.isBuild(step.getToolCode())
                || step.getIdempotencyKey() == null)
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.5"));
        JSONObject receipt = JSON.parseObject(step.getOutputJson());
        if (receipt == null
                || !projectId.equals(receipt.getString("projectId"))
                || !"BUILT".equals(receipt.getString("state")))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.4"));
        var worker = workers.getIfAvailable();
        if (worker == null)
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.6"));
        var file = worker.nativeArtifact(actor, projectId, "runtime-" + SecureUtil.sha256(step.getIdempotencyKey()));
        var metadata = receipt.getJSONArray("nativeArtifacts");
        if (metadata == null
                || metadata.size() != 1
                || !file.sha256().equals(metadata.getJSONObject(0).getString("sha256")))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.7"));
        return file;
    }

    public JSONObject read(Long actor, String projectId, Long stepId) throws IOException {
        projects.requireRead(actor, projectId);
        var step = stepId == null ? null : steps.selectById(stepId);
        if (step == null
                || !"0".equals(step.getDelFlag())
                || !"SUCCEEDED".equals(step.getStatus())
                || !PrevizRuntimeToolProvider.isBuild(step.getToolCode())
                || step.getIdempotencyKey() == null
                || step.getIdempotencyKey().isBlank())
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.5"));
        JSONObject receipt = JSON.parseObject(step.getOutputJson());
        if (receipt == null
                || !projectId.equals(receipt.getString("projectId"))
                || !"BUILT".equals(receipt.getString("state")))
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.8"));
        PrevizLocalBuildService worker = workers.getIfAvailable();
        if (worker == null)
            throw new ServiceException(Messages.get("error.application_core.previz.service.previz_artifact_service.9"));
        String jobId = "runtime-" + SecureUtil.sha256(step.getIdempotencyKey());
        JSONObject result = worker.artifact(actor, projectId, jobId);
        if (!java.util.Objects.equals(receipt.getString("sourceSha256"), result.getString("sourceSha256")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_artifact_service.10"));
        result.put("runtimeStepId", String.valueOf(stepId));
        result.put("runtimeRunId", String.valueOf(step.getRunId()));
        addApprovedEntry(result, stepId, step.getRunId());
        if (receipt.containsKey("editorVersion")) result.put("editorVersion", receipt.getString("editorVersion"));
        return result;
    }

    private void addApprovedEntry(JSONObject result, Long stepId, Long runId) {
        String payload = approvals.approvedBuildPayload(stepId, runId);
        if (payload == null) return;
        if (payload.length() > 2 * 1024 * 1024)
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_artifact_service.11"));
        JSONObject prepared = JSON.parseObject(payload);
        String entry = prepared.getString("entry");
        if (entry == null) return;
        if (entry.isBlank()
                || entry.length() > 240
                || entry.startsWith("/")
                || entry.contains("\\")
                || entry.contains(":")
                || java.util.Arrays.stream(entry.split("/", -1))
                        .anyMatch(p -> p.isEmpty() || p.equals(".") || p.equals("..")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_artifact_service.12"));
        if (!java.util.Objects.equals(prepared.getString("engine"), result.getString("engine"))
                || !java.util.Objects.equals(prepared.getString("sourceVersion"), result.getString("sourceVersionId")))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.service.previz_artifact_service.13"));
        result.put("entry", entry);
        if (prepared.get("operation") instanceof JSONObject operation) result.put("operation", operation);
    }
}
