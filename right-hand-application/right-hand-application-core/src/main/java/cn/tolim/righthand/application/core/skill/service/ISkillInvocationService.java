package cn.tolim.righthand.application.core.skill.service;

import cn.tolim.righthand.application.core.skill.dto.SkillInvocationRequests;
import cn.tolim.righthand.application.core.skill.vo.SkillInvocationVO;
import java.util.List;

public interface ISkillInvocationService {
    String LEGACY_AUTHORITY_PUBLISHED_AGENT = "PUBLISHED_AGENT";
    String LEGACY_AUTHORITY_DRAFT_TRIAL = "DRAFT_TRIAL";

    SkillInvocationVO invoke(
            SkillInvocationRequests.InvokeRequest request, Long userId, String operator, String invokeSource);

    SkillInvocationVO invokeFixedVersion(
            SkillInvocationRequests.InvokeRequest request,
            Long expectedVersionId,
            String expectedPackageDigest,
            Long userId,
            String operator,
            String invokeSource);

    LegacyFixedVersionResult invokeLegacyFixedVersion(
            SkillInvocationRequests.InvokeRequest request,
            Long expectedVersionId,
            String expectedPackageDigest,
            LegacyFixedVersionAuthority authority,
            Long userId,
            String operator);

    record LegacyFixedVersionResult(Long runId, SkillInvocationVO view, boolean recoveryRequired) {
        public static LegacyFixedVersionResult complete(SkillInvocationVO view) {
            if (view == null || view.getRunId() == null) {
                throw new IllegalArgumentException("Legacy Skill complete result requires a Run");
            }
            return new LegacyFixedVersionResult(view.getRunId(), view, false);
        }

        public static LegacyFixedVersionResult recovery(Long runId) {
            if (runId == null || runId <= 0) {
                throw new IllegalArgumentException("Legacy Skill recovery result requires a Run ID");
            }
            return new LegacyFixedVersionResult(runId, null, true);
        }
    }

    record LegacyFixedVersionAuthority(
            String mode,
            Long agentId,
            Long agentVersionId,
            Long agentDraftId,
            String agentDraftDigest,
            Long testGrantId,
            Long adminUserId,
            String clientRequestId) {
        public static LegacyFixedVersionAuthority publishedAgent(Long agentId, Long agentVersionId) {
            return new LegacyFixedVersionAuthority(
                    LEGACY_AUTHORITY_PUBLISHED_AGENT, agentId, agentVersionId, null, null, null, null, null);
        }

        public static LegacyFixedVersionAuthority draftTrial(
                Long agentId,
                Long agentDraftId,
                String agentDraftDigest,
                Long testGrantId,
                Long adminUserId,
                String clientRequestId) {
            return new LegacyFixedVersionAuthority(
                    LEGACY_AUTHORITY_DRAFT_TRIAL,
                    agentId,
                    null,
                    agentDraftId,
                    agentDraftDigest,
                    testGrantId,
                    adminUserId,
                    clientRequestId);
        }
    }

    SkillInvocationVO findByAssistantIdentity(
            Long assistantRuntimeRunId,
            Long assistantParentStepId,
            String assistantOuterStableStepKey,
            Integer assistantAttemptNo,
            Long userId);

    SkillInvocationVO respond(SkillInvocationRequests.RespondRequest request, Long userId, String operator);

    SkillInvocationVO getRun(Long runId, Long userId);

    SkillInvocationVO.HistoryPage listHistory(SkillInvocationRequests.HistoryRequest request, Long userId);

    List<SkillInvocationVO.EventView> listEvents(SkillInvocationRequests.EventPageRequest request, Long userId);

    void cancel(Long runId, Long userId, String operator);

    void reconcileMediaTask(Long mediaTaskId);

    void reconcileStaleRuns();
}
