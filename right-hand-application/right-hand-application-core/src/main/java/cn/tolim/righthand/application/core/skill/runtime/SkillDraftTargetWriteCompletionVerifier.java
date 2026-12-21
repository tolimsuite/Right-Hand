package cn.tolim.righthand.application.core.skill.runtime;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.effect.VerifiedRuntimeToolEffect;
import cn.tolim.righthand.application.core.runtime.assistant.execution.AssistantTargetWriteCompletionVerifier;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillDraft;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillDraftMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.service.SkillAuthoringStorageService;
import cn.tolim.righthand.support.exception.ServiceException;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Objects;
import java.util.Set;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;
import org.springframework.transaction.annotation.Transactional;

@Component
@RequiredArgsConstructor
public class SkillDraftTargetWriteCompletionVerifier implements AssistantTargetWriteCompletionVerifier {
    private final RightHandSkillMapper skills;
    private final RightHandSkillDraftMapper drafts;

    @Override
    public Set<String> supportedToolCodes() {
        return cn.tolim.righthand.application.core.runtime.assistant.NativeSkillAuthoringContract.proposalToolCodes();
    }

    @Override
    @Transactional(rollbackFor = Exception.class)
    public void requireCurrentWrite(VerifiedRuntimeToolEffect effect) {
        if (effect == null
                || !positive(effect.userId())
                || !positive(effect.runId())
                || !positive(effect.stepId())
                || !cn.tolim.righthand.application.core.runtime.assistant.NativeSkillAuthoringContract.isProposalTool(
                        effect.toolCode())
                || !"1.0.0".equals(effect.contractVersion())
                || effect.schemaDigest() == null
                || !effect.schemaDigest().matches("[0-9a-f]{64}")
                || StrUtil.isBlank(effect.idempotencyKey())
                || effect.outputArtifactRefs() == null
                || !effect.outputArtifactRefs().isEmpty()) invalid();
        JSONObject input = object(effect.argumentsJson());
        JSONObject output = object(effect.outputJson());
        Long skillId = positiveId(output.get("skillId"));
        Long draftId = positiveId(output.get("draftId"));
        if (!positive(skillId) || !positive(draftId)) invalid();
        String requestKey = SkillDraftProposalReceiptPolicy.requestKey(
                effect.runId(), effect.stepId(), effect.idempotencyKey(), input);
        RightHandSkill skill = skills
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .eq(RightHandSkill::getId, skillId)
                        .eq(RightHandSkill::getOwnerUserId, effect.userId())
                        .eq(RightHandSkill::getDelFlag, "0")
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandSkillDraft draft = drafts
                .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                        .eq(RightHandSkillDraft::getId, draftId)
                        .eq(RightHandSkillDraft::getOwnerUserId, effect.userId())
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (skill == null
                || draft == null
                || !Objects.equals(skill.getId(), skillId)
                || !"USER".equals(skill.getOwnerType())
                || !Objects.equals(skill.getOwnerUserId(), effect.userId())
                || !Objects.equals(skill.getSkillCode(), input.getString("skillCode"))
                || !"PRIVATE".equals(skill.getVisibility())
                || !"0".equals(skill.getDelFlag())
                || skill.getCurrentVersionId() != null
                || !"1".equals(skill.getStatus())
                || !Objects.equals(draft.getId(), draftId)
                || !Objects.equals(draft.getSkillId(), skillId)
                || !Objects.equals(draft.getOwnerUserId(), effect.userId())
                || !Objects.equals(draft.getCreatorRunId(), effect.runId())
                || !Objects.equals(draft.getCreatorStepId(), effect.stepId())
                || !Objects.equals(draft.getCreatorRequestKey(), requestKey)
                || !"EDITING".equals(draft.getStatus())
                || StrUtil.isBlank(draft.getActiveKey())
                || StrUtil.isBlank(draft.getDraftJson())
                || draft.getDraftDigest() == null
                || !draft.getDraftDigest().matches("[0-9a-f]{64}")
                || !Objects.equals(draft.getDraftDigest(), SecureUtil.sha256(draft.getDraftJson()))) invalid();
        var receipt = new SkillAuthoringStorageService.AuthoringDraftReceipt(
                skillId, draftId, draft.getDraftDigest(), draft.getProvenanceJson());
        JSONObject current =
                SkillDraftProposalReceiptPolicy.project(receipt, effect.runId(), effect.stepId(), requestKey, input);
        if (!object(current.toJSONString()).equals(output)) invalid();
    }

    private static boolean positive(Long id) {
        return id != null && id > 0;
    }

    private static Long positiveId(Object raw) {
        Long id = raw instanceof Integer value ? value.longValue() : raw instanceof Long value ? value : null;
        if (!positive(id)) invalid();
        return id;
    }

    private static JSONObject object(String json) {
        if (StrUtil.isBlank(json)) invalid();
        try {
            JSONObject value = JSON.parseObject(json);
            if (value != null) return value;
        } catch (RuntimeException malformed) {
            throw new ServiceException("COMPLETION_TARGET_EVIDENCE_INVALID");
        }
        throw new ServiceException("COMPLETION_TARGET_EVIDENCE_INVALID");
    }

    private static void invalid() {
        throw new ServiceException("COMPLETION_TARGET_EVIDENCE_INVALID");
    }
}
