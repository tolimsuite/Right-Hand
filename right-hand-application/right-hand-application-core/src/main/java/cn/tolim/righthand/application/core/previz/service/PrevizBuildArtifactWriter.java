package cn.tolim.righthand.application.core.previz.service;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.artifact.dto.ArtifactWriteRequests;
import cn.tolim.righthand.application.core.assistant.artifact.service.AssistantArtifactWriter;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimePlan;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimePlanMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolPreparedInvocation;
import cn.tolim.righthand.application.core.runtime.tool.RuntimeToolResult;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@org.springframework.boot.autoconfigure.condition.ConditionalOnProperty(
        prefix = "right-hand.previz.runtime",
        name = "enabled",
        havingValue = "true")
@RequiredArgsConstructor
public class PrevizBuildArtifactWriter {
    private final AssistantArtifactWriter writer;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandRuntimePlanMapper plans;

    @Transactional(rollbackFor = Exception.class)
    public RuntimeToolResult archive(RuntimeToolPreparedInvocation prepared, RuntimeToolResult result) {
        if (!"SUCCEEDED".equals(result.getStatus())) return result;
        JSONObject receipt = JSON.parseObject(result.getOutputJson());
        boolean preview = PrevizRuntimeToolProvider.RENDER_PREVIEW.equals(prepared.getToolCode());
        JSONObject artifact = receipt == null ? null : receipt.getJSONObject("artifact");
        if (preview
                ? receipt == null
                        || !digest(receipt.getString("imageId"))
                        || !digest(receipt.getString("sha256"))
                        || !receipt.getString("imageId").equals(receipt.getString("sha256"))
                : artifact == null
                        || !"BUILT".equals(receipt.getString("state"))
                        || !digest(artifact.getString("sha256"))
                        || !digest(receipt.getString("sourceSha256")))
            throw new ServiceException("PREVIZ_BUILD_RECEIPT_INVALID");
        var run = runs.selectById(prepared.getRunId());
        if (run == null
                || !Objects.equals(run.getUserId(), prepared.getUserId())
                || !Objects.equals(run.getPlanRevision(), prepared.getPlanRevision()))
            throw new ServiceException("PREVIZ_BUILD_IDENTITY_CHANGED");
        var plan = plans.selectOne(new LambdaQueryWrapper<RightHandRuntimePlan>()
                .eq(RightHandRuntimePlan::getRunId, run.getId())
                .eq(RightHandRuntimePlan::getRevision, prepared.getPlanRevision())
                .eq(RightHandRuntimePlan::getDelFlag, "0"));
        String logicalId = null;
        if (plan != null) {
            var steps = JSON.parseObject(plan.getDefinitionJson()).getJSONArray("steps");
            if (steps != null)
                for (Object item : steps) {
                    if (!(item instanceof JSONObject step)
                            || !Objects.equals(prepared.getStableStepId(), step.getString("stableStepId"))) continue;
                    if (!prepared.getToolCode().equals(step.getString("bindingCode")))
                        throw new ServiceException("PREVIZ_BUILD_PLAN_CHANGED");
                    var ids = step.getJSONArray("outputLogicalArtifactIds");
                    if (ids != null && ids.size() == 1) logicalId = ids.getString(0);
                }
        }
        if (logicalId == null || !logicalId.matches("[A-Za-z0-9][A-Za-z0-9._:-]{0,63}"))
            return result.failOutputContract(
                    "PREVIZ_BUILD_OUTPUT_REQUIRED",
                    Messages.get("error.application_core.previz.service.previz_build_artifact_writer.1"));
        receipt.put("runtimeStepId", String.valueOf(prepared.getRuntimeStepId()));
        JSONObject context = JSON.parseObject(prepared.getContextManifestJson());
        var references = context == null ? null : context.getJSONArray("refs");
        if (!preview && references != null)
            for (Object raw : references) {
                if (!(raw instanceof JSONObject reference) || !"PREVIZ_EDITOR".equals(reference.getString("kind")))
                    continue;
                JSONObject canonical = reference.getJSONObject("canonicalRef");
                if (canonical == null
                        || !Objects.equals(receipt.getString("projectId"), canonical.getString("previzProjectId"))
                        || receipt.containsKey("editorVersion"))
                    throw new ServiceException("PREVIZ_EDITOR_CONTEXT_INVALID");
                receipt.put("editorVersion", canonical.getString("objectId"));
            }
        String content = receipt.toJSONString();
        String hash = SecureUtil.sha256(content);
        var create = new ArtifactWriteRequests.CreateCandidate();
        create.setRunId(run.getId());
        create.setStepId(prepared.getRuntimeStepId());
        create.setLogicalArtifactId(logicalId);
        create.setArtifactType(preview ? "PREVIZ_PREVIEW" : "PREVIZ_SCENE");
        create.setSchemaVersion("1.0");
        create.setAgentVersionId(run.getVersionId());
        create.setPlanRevision(prepared.getPlanRevision());
        create.setSourceContextDigest(run.getContextDigest());
        create.setSourceContextRefsJson("[]");
        create.setContentHash(hash);
        create.setExpectedChunkCount(1);
        create.setSummary(preview ? "真实单帧预览归档；画面质量由实际图像核验" : "三维场景构建清单；视觉预览与采用状态单独核验");
        create.setMetadataJson(JSON.toJSONString(java.util.Map.of(
                "technicalStatus",
                "SUCCEEDED",
                "creativeQualityVerified",
                false,
                "projectId",
                receipt.getString("projectId"),
                preview ? "imageSha256" : "sourceSha256",
                preview ? receipt.getString("sha256") : receipt.getString("sourceSha256"))));
        var ref = writer.createCandidate(create, prepared.getRunLease(), prepared.getStepLease());
        if (!"FINALIZED".equals(ref.getStatus())) {
            var chunk = new ArtifactWriteRequests.AppendChunk();
            chunk.setRunId(run.getId());
            chunk.setStepId(prepared.getRuntimeStepId());
            chunk.setArtifactId(ref.getArtifactId());
            chunk.setChunkIndex(0);
            chunk.setCharStart(0);
            chunk.setContent(content);
            chunk.setContentHash(hash);
            writer.appendChunk(chunk, prepared.getRunLease(), prepared.getStepLease());
            var finish = new ArtifactWriteRequests.FinalizeCandidate();
            finish.setRunId(run.getId());
            finish.setStepId(prepared.getRuntimeStepId());
            finish.setArtifactId(ref.getArtifactId());
            finish.setExpectedChunkCount(1);
            finish.setContentHash(hash);
            ref = writer.finalizeCandidate(finish, prepared.getRunLease(), prepared.getStepLease());
        }
        receipt.put("artifactRef", ref.getRef());
        result.setOutputJson(receipt.toJSONString());
        result.setOutputArtifactRefs(List.of(ref.getRef()));
        return result;
    }

    private static boolean digest(String value) {
        return value != null && value.matches("[a-f0-9]{64}");
    }
}
