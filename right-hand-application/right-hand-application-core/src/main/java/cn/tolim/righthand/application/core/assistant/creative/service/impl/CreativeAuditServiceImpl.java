package cn.tolim.righthand.application.core.assistant.creative.service.impl;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifact;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeArtifactReview;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceChunk;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceCoverage;
import cn.tolim.righthand.application.core.assistant.artifact.domain.RightHandRuntimeSourceRevision;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeArtifactMapper;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeArtifactReviewMapper;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeSourceChunkMapper;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeSourceCoverageMapper;
import cn.tolim.righthand.application.core.assistant.artifact.mapper.RightHandRuntimeSourceRevisionMapper;
import cn.tolim.righthand.application.core.assistant.creative.dto.CreativeAuditRequests;
import cn.tolim.righthand.application.core.assistant.creative.service.CreativeAuditService;
import cn.tolim.righthand.application.core.runtime.assistant.RuntimeLease;
import cn.tolim.righthand.application.core.runtime.assistant.recovery.AssistantRuntimeLeaseService;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.conditions.update.LambdaUpdateWrapper;
import jakarta.annotation.Resource;
import java.util.Date;
import java.util.Objects;
import java.util.Set;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
public class CreativeAuditServiceImpl implements CreativeAuditService {
    private static final Set<String> COVERAGE = Set.of("PENDING", "READ", "USED", "SKIPPED", "FAILED");
    private static final Set<String> VERDICTS = Set.of("PASS", "CHANGES_REQUESTED", "REJECT");

    @Resource
    private AssistantRuntimeLeaseService leaseService;

    @Resource
    private RightHandRuntimeRunMapper runMapper;

    @Resource
    private RightHandRuntimeRunStepMapper stepMapper;

    @Resource
    private RightHandRuntimeSourceRevisionMapper sourceRevisionMapper;

    @Resource
    private RightHandRuntimeSourceChunkMapper sourceChunkMapper;

    @Resource
    private RightHandRuntimeSourceCoverageMapper coverageMapper;

    @Resource
    private RightHandRuntimeArtifactMapper artifactMapper;

    @Resource
    private RightHandRuntimeArtifactReviewMapper reviewMapper;

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long markCoverage(
            CreativeAuditRequests.CoverageMark request, RuntimeLease runLease, RuntimeLease stepLease) {
        RightHandRuntimeRun run = requireFence(
                request == null ? null : request.getRunId(),
                request == null ? null : request.getStepId(),
                runLease,
                stepLease);
        positive(request.getSourceRevisionId(), "sourceRevisionId");
        if (request.getChunkIndex() == null || request.getChunkIndex() < 0) invalid("chunkIndex");
        text(request.getPurpose(), 40, "purpose");
        if (!COVERAGE.contains(request.getCoverageStatus())) invalid("coverageStatus");
        if (request.getExpectedRevision() == null || request.getExpectedRevision() < 0) invalid("expectedRevision");
        if (request.getNotes() != null && request.getNotes().length() > 1000) invalid("notes");
        RightHandRuntimeSourceRevision source = sourceRevisionMapper.selectById(request.getSourceRevisionId());
        RightHandRuntimeSourceChunk chunk = sourceChunkMapper.selectOne(
                new com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper<RightHandRuntimeSourceChunk>()
                        .eq(RightHandRuntimeSourceChunk::getSourceRevisionId, request.getSourceRevisionId())
                        .eq(RightHandRuntimeSourceChunk::getChunkIndex, request.getChunkIndex())
                        .eq(RightHandRuntimeSourceChunk::getStatus, "ACTIVE"));
        if (source == null
                || chunk == null
                || !Objects.equals(source.getUserId(), run.getUserId())
                || !"0".equals(source.getDelFlag())) invalid("sourceRevisionId");
        if (request.getEvidenceArtifactId() != null) requireArtifactOwner(run, request.getEvidenceArtifactId());

        RightHandRuntimeSourceCoverage row = coverageMapper.selectForUpdate(
                request.getRunId(), request.getSourceRevisionId(), request.getChunkIndex(), request.getPurpose());
        Date now = new Date();
        if (row == null) {
            if (request.getExpectedRevision() != 0L) invalid("expectedRevision");
            row = new RightHandRuntimeSourceCoverage();
            row.setRunId(request.getRunId());
            row.setStepId(request.getStepId());
            row.setSourceRevisionId(request.getSourceRevisionId());
            row.setChunkIndex(request.getChunkIndex());
            row.setPurpose(request.getPurpose());
            row.setCoverageStatus(request.getCoverageStatus());
            row.setEvidenceArtifactId(request.getEvidenceArtifactId());
            row.setRevision(0L);
            row.setNotes(request.getNotes());
            row.setStatus("ACTIVE");
            row.setDelFlag("0");
            row.setCreateBy(stepLease.getOwner());
            row.setCreateTime(now);
            row.setUpdateBy(stepLease.getOwner());
            row.setUpdateTime(now);
            coverageMapper.insert(row);
            return row.getRevision();
        }
        if (!Objects.equals(row.getRevision(), request.getExpectedRevision())) invalid("expectedRevision");
        long next = row.getRevision() + 1L;
        int updated = coverageMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandRuntimeSourceCoverage>()
                        .set(RightHandRuntimeSourceCoverage::getStepId, request.getStepId())
                        .set(RightHandRuntimeSourceCoverage::getCoverageStatus, request.getCoverageStatus())
                        .set(RightHandRuntimeSourceCoverage::getEvidenceArtifactId, request.getEvidenceArtifactId())
                        .set(RightHandRuntimeSourceCoverage::getNotes, request.getNotes())
                        .set(RightHandRuntimeSourceCoverage::getRevision, next)
                        .set(RightHandRuntimeSourceCoverage::getUpdateBy, stepLease.getOwner())
                        .set(RightHandRuntimeSourceCoverage::getUpdateTime, now)
                        .eq(RightHandRuntimeSourceCoverage::getId, row.getId())
                        .eq(RightHandRuntimeSourceCoverage::getRevision, request.getExpectedRevision())
                        .eq(RightHandRuntimeSourceCoverage::getDelFlag, "0"));
        if (updated != 1) invalid("expectedRevision");
        return next;
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public Long recordReview(
            CreativeAuditRequests.ReviewRecord request, RuntimeLease runLease, RuntimeLease stepLease) {
        RightHandRuntimeRun run = requireFence(
                request == null ? null : request.getRunId(),
                request == null ? null : request.getStepId(),
                runLease,
                stepLease);
        positive(request.getArtifactId(), "artifactId");
        positive(request.getReviewArtifactId(), "reviewArtifactId");
        if (!VERDICTS.contains(request.getVerdict())) invalid("verdict");
        try {
            if (!(JSON.parse(request.getSeverityCountsJson()) instanceof java.util.Map<?, ?>))
                invalid("severityCountsJson");
        } catch (RuntimeException error) {
            invalid("severityCountsJson");
        }
        RightHandRuntimeArtifact target = requireArtifactOwner(run, request.getArtifactId());
        RightHandRuntimeArtifact reviewArtifact = requireArtifactOwner(run, request.getReviewArtifactId());
        JSONObject reviewMetadata;
        try {
            reviewMetadata = JSON.parseObject(reviewArtifact.getMetadataJson());
        } catch (RuntimeException invalid) {
            reviewMetadata = null;
        }
        String targetRef = "artifact:" + target.getLogicalArtifactId() + ":" + target.getRevision();
        if (!"FINALIZED".equals(target.getStatus())
                || !"FINALIZED".equals(reviewArtifact.getStatus())
                || "REVIEW_REPORT".equals(target.getArtifactType())
                || !"REVIEW_REPORT".equals(reviewArtifact.getArtifactType())
                || !Objects.equals(reviewArtifact.getProducerRunId(), request.getRunId())
                || !Objects.equals(reviewArtifact.getProducerStepId(), request.getStepId())
                || reviewMetadata == null
                || !Objects.equals(reviewMetadata.getString("reviewSubjectRef"), targetRef)
                || !Objects.equals(reviewMetadata.getString("reviewSubjectContentHash"), target.getContentHash())
                || reviewMetadata.getString("reviewSubmissionPromptDigest") == null
                || !reviewMetadata.getString("reviewSubmissionPromptDigest").matches("[0-9a-f]{64}")) {
            invalid("review artifact");
        }
        RightHandRuntimeArtifactReview replay = reviewMapper.selectReceipt(
                request.getArtifactId(), request.getReviewArtifactId(), request.getRunId(), request.getStepId());
        if (replay != null) {
            if (!Objects.equals(replay.getVerdict(), request.getVerdict())
                    || !Objects.equals(replay.getSeverityCountsJson(), request.getSeverityCountsJson()))
                invalid("review receipt");
            return replay.getId();
        }
        Date now = new Date();
        RightHandRuntimeArtifactReview receipt = new RightHandRuntimeArtifactReview();
        receipt.setArtifactId(request.getArtifactId());
        receipt.setReviewArtifactId(request.getReviewArtifactId());
        receipt.setReviewerRunId(request.getRunId());
        receipt.setReviewerStepId(request.getStepId());
        receipt.setVerdict(request.getVerdict());
        receipt.setSeverityCountsJson(request.getSeverityCountsJson());
        receipt.setContentHash(reviewArtifact.getContentHash());
        receipt.setStatus("ACTIVE");
        receipt.setDelFlag("0");
        receipt.setCreateBy(stepLease.getOwner());
        receipt.setCreateTime(now);
        receipt.setUpdateBy(stepLease.getOwner());
        receipt.setUpdateTime(now);
        reviewMapper.insert(receipt);
        artifactMapper.update(
                null,
                new LambdaUpdateWrapper<RightHandRuntimeArtifact>()
                        .set(RightHandRuntimeArtifact::getReviewStatus, request.getVerdict())
                        .set(RightHandRuntimeArtifact::getUpdateBy, stepLease.getOwner())
                        .set(RightHandRuntimeArtifact::getUpdateTime, now)
                        .eq(RightHandRuntimeArtifact::getId, target.getId())
                        .eq(RightHandRuntimeArtifact::getContentHash, target.getContentHash())
                        .eq(RightHandRuntimeArtifact::getStatus, "FINALIZED")
                        .eq(RightHandRuntimeArtifact::getDelFlag, "0"));
        return receipt.getId();
    }

    private RightHandRuntimeArtifact requireArtifactOwner(RightHandRuntimeRun callerRun, Long artifactId) {
        RightHandRuntimeArtifact artifact = artifactMapper.selectById(artifactId);
        RightHandRuntimeRun producer = artifact == null ? null : runMapper.selectById(artifact.getProducerRunId());
        if (artifact == null
                || producer == null
                || !Objects.equals(producer.getUserId(), callerRun.getUserId())
                || !"0".equals(artifact.getDelFlag())) invalid("artifactId");
        return artifact;
    }

    private RightHandRuntimeRun requireFence(Long runId, Long stepId, RuntimeLease runLease, RuntimeLease stepLease) {
        positive(runId, "runId");
        positive(stepId, "stepId");
        Date now = new Date();
        if (!leaseService.isRunLeaseCurrent(runId, runLease, now)) invalid("run lease");
        RightHandRuntimeRun run = runMapper.selectById(runId);
        RightHandRuntimeRunStep step = stepMapper.selectById(stepId);
        if (run == null
                || step == null
                || !Objects.equals(step.getRunId(), runId)
                || stepLease == null
                || StrUtil.isBlank(stepLease.getOwner())
                || !Objects.equals(step.getLeaseOwner(), stepLease.getOwner())
                || !Objects.equals(step.getFencingToken(), stepLease.getFencingToken())
                || step.getLeaseUntil() == null
                || !step.getLeaseUntil().after(now)) invalid("step lease");
        return run;
    }

    private void positive(Long value, String field) {
        if (value == null || value < 1) invalid(field);
    }

    private void text(String value, int max, String field) {
        if (StrUtil.isBlank(value) || value.length() > max) invalid(field);
    }

    private void invalid(String field) {
        throw new IllegalArgumentException("Invalid creative audit " + field);
    }
}
