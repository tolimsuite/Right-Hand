package cn.tolim.righthand.application.core.skill.service;

import cn.hutool.core.util.StrUtil;
import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRunStep;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunStepMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillDraft;
import cn.tolim.righthand.application.core.skill.dto.SkillAdminRequests;
import cn.tolim.righthand.application.core.skill.dto.SkillPackageAdminRequests;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillDraftMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.vo.SkillPackageAdminVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.Date;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.regex.Pattern;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class SkillAuthoringStorageService {
    private static final Pattern SKILL_CODE = Pattern.compile("[a-z][a-z0-9_]{1,63}");
    private static final String PROPOSAL_RECEIPT_SCHEMA = "skill-proposal-receipt/v1";
    private final RightHandSkillMapper skillMapper;
    private final ISkillPackageAdminService packageAdminService;
    private final RightHandSkillDraftMapper draftMapper;
    private final RightHandRuntimeRunMapper runtimeRunMapper;
    private final RightHandRuntimeRunStepMapper runtimeRunStepMapper;

    @Transactional(rollbackFor = Exception.class)
    public AuthoringDraftReceipt createPrivateDraft(AuthoringDraftCommand command) {
        validate(command);
        lockTrustedCreatorExecution(command);
        RightHandSkillDraft existing = draftMapper
                .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                        .eq(RightHandSkillDraft::getCreatorRequestKey, command.creatorRequestKey())
                        .last("limit 1 for update"))
                .stream()
                .findFirst()
                .orElse(null);
        if (existing != null) {
            if (!Objects.equals(existing.getOwnerUserId(), command.ownerUserId())
                    || !Objects.equals(existing.getCreatorRunId(), command.creatorRunId())
                    || !Objects.equals(existing.getCreatorStepId(), command.creatorStepId())) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.1"));
            }
            return immutableProposalReceipt(existing);
        }
        SkillAdminRequests.CreateRequest identity = command.identity();
        identity.setVisibility("PRIVATE");
        identity.setCacheToDisk(false);
        RightHandSkill skill = insertPrivateIdentity(identity, command.ownerUserId(), command.operatorName());
        SkillPackageAdminRequests.DraftSaveRequest payload = command.draft();
        payload.setSkillId(skill.getId());
        payload.setBaseVersionId(null);
        SkillPackageAdminVO.ValidationResult validation = packageAdminService.validateDraft(payload);
        if (!Boolean.TRUE.equals(validation.getValid())) {
            String problems = validation.getErrors().stream()
                    .limit(8)
                    .map(error -> error.getField() + ": " + error.getMessage())
                    .collect(java.util.stream.Collectors.joining("；"));
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.2"));
        }
        SkillPackageAdminVO.DraftDetail draft =
                packageAdminService.saveDraft(payload, command.ownerUserId(), command.operatorName());
        Map<String, Object> provenance = new LinkedHashMap<>();
        provenance.put("source", "TRUSTED_SKILL_CREATOR");
        provenance.put("creatorRunId", command.creatorRunId());
        provenance.put("creatorStepId", command.creatorStepId());
        provenance.put("creatorRequestKey", command.creatorRequestKey());
        provenance.put("sourceMode", command.sourceMode());
        provenance.put(
                "authorizedSources",
                command.authorizedSources().stream()
                        .map(source -> Map.of(
                                "kind", source.kind(),
                                "canonicalRef", JSON.parseObject(source.canonicalRefJson()),
                                "contentRefDigest", source.contentRefDigest()))
                        .toList());
        Map<String, Object> proposalReceipt = new LinkedHashMap<>();
        proposalReceipt.put("schema", PROPOSAL_RECEIPT_SCHEMA);
        proposalReceipt.put("skillId", skill.getId());
        proposalReceipt.put("draftId", draft.getDraftId());
        proposalReceipt.put("draftDigest", draft.getDraftDigest());
        proposalReceipt.put("visibility", "PRIVATE");
        proposalReceipt.put("status", "DRAFT");
        proposalReceipt.put("published", false);
        provenance.put("proposalReceipt", proposalReceipt);
        String provenanceJson = JSON.toJSONString(provenance);
        RightHandSkillDraft update = new RightHandSkillDraft();
        update.setId(draft.getDraftId());
        update.setCreatorRunId(command.creatorRunId());
        update.setCreatorStepId(command.creatorStepId());
        update.setCreatorRequestKey(command.creatorRequestKey());
        update.setProvenanceJson(provenanceJson);
        try {
            int changed = draftMapper.update(
                    update,
                    Wrappers.<RightHandSkillDraft>lambdaUpdate()
                            .eq(RightHandSkillDraft::getId, draft.getDraftId())
                            .eq(RightHandSkillDraft::getOwnerUserId, command.ownerUserId())
                            .isNull(RightHandSkillDraft::getCreatorRequestKey));
            if (changed != 1)
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.3"));
        } catch (DuplicateKeyException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.4"));
        }
        return immutableProposalReceipt(skill.getId(), draft.getDraftId(), provenanceJson);
    }

    @Transactional(readOnly = true)
    public AuthoringDraftReceipt findPrivateDraftReceipt(
            String creatorRequestKey, Long ownerUserId, Long creatorRunId, Long creatorStepId) {
        if (StrUtil.isBlank(creatorRequestKey)
                || ownerUserId == null
                || ownerUserId <= 0
                || creatorRunId == null
                || creatorRunId <= 0
                || creatorStepId == null
                || creatorStepId <= 0) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.5"));
        }
        RightHandSkillDraft existing = draftMapper
                .selectList(Wrappers.<RightHandSkillDraft>lambdaQuery()
                        .eq(RightHandSkillDraft::getCreatorRequestKey, creatorRequestKey)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (existing == null) return null;
        if (!Objects.equals(existing.getOwnerUserId(), ownerUserId)
                || !Objects.equals(existing.getCreatorRunId(), creatorRunId)
                || !Objects.equals(existing.getCreatorStepId(), creatorStepId)) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.6"));
        }
        return immutableProposalReceipt(existing);
    }

    @Transactional(readOnly = true)
    public Long findSavedConversationDraft(Long requestingRunId, String skillCode) {
        if (requestingRunId == null
                || skillCode == null
                || !SKILL_CODE.matcher(skillCode).matches()) return null;
        RightHandRuntimeRun requester = conversationRun(requestingRunId);
        if (requester == null || requester.getUserId() == null || requester.getSessionId() == null) return null;
        RightHandSkill skill = skillMapper.selectOne(Wrappers.<RightHandSkill>lambdaQuery()
                .select(RightHandSkill::getId, RightHandSkill::getSkillCode)
                .eq(RightHandSkill::getSkillCode, skillCode)
                .eq(RightHandSkill::getOwnerType, "USER")
                .eq(RightHandSkill::getOwnerUserId, requester.getUserId())
                .eq(RightHandSkill::getVisibility, "PRIVATE")
                .isNull(RightHandSkill::getCurrentVersionId)
                .eq(RightHandSkill::getDelFlag, "0"));
        if (skill == null || !skillCode.equals(skill.getSkillCode())) return null;
        RightHandSkillDraft draft = draftMapper.selectOne(Wrappers.<RightHandSkillDraft>lambdaQuery()
                .select(
                        RightHandSkillDraft::getId,
                        RightHandSkillDraft::getSkillId,
                        RightHandSkillDraft::getCreatorRunId,
                        RightHandSkillDraft::getCreatorStepId,
                        RightHandSkillDraft::getProvenanceJson)
                .eq(RightHandSkillDraft::getActiveKey, requester.getUserId() + ":" + skill.getId())
                .eq(RightHandSkillDraft::getSkillId, skill.getId())
                .eq(RightHandSkillDraft::getOwnerUserId, requester.getUserId())
                .eq(RightHandSkillDraft::getStatus, "EDITING")
                .isNotNull(RightHandSkillDraft::getCreatorRunId)
                .isNotNull(RightHandSkillDraft::getCreatorStepId));
        if (draft == null || draft.getCreatorRunId() >= requestingRunId) return null;
        RightHandRuntimeRun creator = conversationRun(draft.getCreatorRunId());
        if (creator == null
                || !Objects.equals(creator.getUserId(), requester.getUserId())
                || !Objects.equals(creator.getSessionId(), requester.getSessionId())
                || !Objects.equals(creator.getWorkspaceId(), requester.getWorkspaceId())
                || !Objects.equals(creator.getProjectId(), requester.getProjectId())) return null;
        RightHandRuntimeRunStep step = runtimeRunStepMapper.selectOne(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                .select(RightHandRuntimeRunStep::getToolCode)
                .eq(RightHandRuntimeRunStep::getId, draft.getCreatorStepId())
                .eq(RightHandRuntimeRunStep::getRunId, creator.getId())
                .eq(RightHandRuntimeRunStep::getStepKind, "TOOL")
                .eq(RightHandRuntimeRunStep::getStatus, "SUCCEEDED")
                .eq(RightHandRuntimeRunStep::getDelFlag, "0"));
        return step != null
                        && cn.tolim.righthand.application.core.runtime.assistant.NativeSkillAuthoringContract
                                .isProposalTool(step.getToolCode())
                ? immutableProposalReceipt(draft).draftId()
                : null;
    }

    private RightHandRuntimeRun conversationRun(Long runId) {
        return runtimeRunMapper.selectOne(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                .select(
                        RightHandRuntimeRun::getId,
                        RightHandRuntimeRun::getUserId,
                        RightHandRuntimeRun::getSessionId,
                        RightHandRuntimeRun::getWorkspaceId,
                        RightHandRuntimeRun::getProjectId)
                .eq(RightHandRuntimeRun::getId, runId)
                .eq(RightHandRuntimeRun::getDelFlag, "0"));
    }

    private static AuthoringDraftReceipt immutableProposalReceipt(RightHandSkillDraft draft) {
        if (draft == null)
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.7"));
        return immutableProposalReceipt(draft.getSkillId(), draft.getId(), draft.getProvenanceJson());
    }

    private static AuthoringDraftReceipt immutableProposalReceipt(
            Long expectedSkillId, Long expectedDraftId, String provenanceJson) {
        try {
            JSONObject provenance = JSON.parseObject(provenanceJson);
            JSONObject receipt = provenance == null ? null : provenance.getJSONObject("proposalReceipt");
            Long skillId = receipt == null ? null : receipt.getLong("skillId");
            Long draftId = receipt == null ? null : receipt.getLong("draftId");
            String draftDigest = receipt == null ? null : receipt.getString("draftDigest");
            Boolean published = receipt == null ? null : receipt.getBoolean("published");
            if (receipt == null
                    || !PROPOSAL_RECEIPT_SCHEMA.equals(receipt.getString("schema"))
                    || !Objects.equals(expectedSkillId, skillId)
                    || !Objects.equals(expectedDraftId, draftId)
                    || skillId == null
                    || skillId <= 0
                    || draftId == null
                    || draftId <= 0
                    || StrUtil.isBlank(draftDigest)
                    || !draftDigest.matches("[0-9a-f]{64}")
                    || !"PRIVATE".equals(receipt.getString("visibility"))
                    || !"DRAFT".equals(receipt.getString("status"))
                    || !Boolean.FALSE.equals(published)) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.7"));
            }
            return new AuthoringDraftReceipt(skillId, draftId, draftDigest, provenanceJson);
        } catch (ServiceException error) {
            throw error;
        } catch (RuntimeException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.7"));
        }
    }

    private void lockTrustedCreatorExecution(AuthoringDraftCommand command) {
        RightHandRuntimeRun run = runtimeRunMapper
                .selectList(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                        .select(
                                RightHandRuntimeRun::getId,
                                RightHandRuntimeRun::getUserId,
                                RightHandRuntimeRun::getDelFlag)
                        .eq(RightHandRuntimeRun::getId, command.creatorRunId())
                        .eq(RightHandRuntimeRun::getDelFlag, "0")
                        .last("limit 1 for update"))
                .stream()
                .findFirst()
                .orElse(null);
        RightHandRuntimeRunStep step = runtimeRunStepMapper
                .selectList(Wrappers.<RightHandRuntimeRunStep>lambdaQuery()
                        .select(
                                RightHandRuntimeRunStep::getId, RightHandRuntimeRunStep::getRunId,
                                RightHandRuntimeRunStep::getToolCode, RightHandRuntimeRunStep::getDelFlag)
                        .eq(RightHandRuntimeRunStep::getId, command.creatorStepId())
                        .eq(RightHandRuntimeRunStep::getDelFlag, "0")
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (run == null
                || !Objects.equals(run.getUserId(), command.ownerUserId())
                || step == null
                || !Objects.equals(step.getRunId(), run.getId())
                || !cn.tolim.righthand.application.core.runtime.assistant.NativeSkillAuthoringContract.isProposalTool(
                        step.getToolCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.8"));
        }
    }

    private RightHandSkill insertPrivateIdentity(
            SkillAdminRequests.CreateRequest request, Long ownerUserId, String operatorName) {
        if (StrUtil.isBlank(request.getSkillCode())
                || !SKILL_CODE.matcher(request.getSkillCode()).matches()
                || StrUtil.isBlank(request.getName())) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.9"));
        }
        Date now = new Date();
        String operator = StrUtil.blankToDefault(StrUtil.trim(operatorName), String.valueOf(ownerUserId));
        RightHandSkill skill = new RightHandSkill();
        skill.setSkillCode(request.getSkillCode());
        skill.setName(StrUtil.trim(request.getName()));
        skill.setDescription(StrUtil.trim(request.getDescription()));
        skill.setIconUrl(StrUtil.trim(request.getIconUrl()));
        skill.setOwnerType("USER");
        skill.setOwnerUserId(ownerUserId);
        skill.setVisibility("PRIVATE");
        skill.setCacheToDisk(false);
        skill.setInvocationScope(StrUtil.blankToDefault(request.getInvocationScope(), "ENTRYPOINT"));
        skill.setExecutorType("PROMPT");
        skill.setModelCode("");
        skill.setInputSchemaJson("{}");
        skill.setOutputSchemaJson("{}");
        skill.setSystemPrompt("");
        skill.setDefinitionJson("{\"outputKind\":\"TEXT\"}");
        skill.setReasoningPolicy("DISABLED");
        skill.setDefaultReasoningEnabled(false);
        skill.setShowReasoningDefault(false);
        skill.setReasoningBudgetTokens(0);
        skill.setMaxOutputTokens(8192);
        skill.setContextWindowTokens(128000);
        skill.setSafetyMarginTokens(2048);
        skill.setConfigHash(SecureUtil.sha256("unpublished|" + skill.getSkillCode()));
        skill.setStatus("1");
        skill.setDelFlag("0");
        skill.setCreateBy(operator);
        skill.setCreateTime(now);
        skill.setUpdateBy(operator);
        skill.setUpdateTime(now);
        try {
            if (skillMapper.insert(skill) != 1)
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.10"));
        } catch (DuplicateKeyException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.11"));
        }
        return skill;
    }

    private static void validate(AuthoringDraftCommand command) {
        if (command == null
                || command.ownerUserId() == null
                || command.ownerUserId() <= 0
                || command.creatorRunId() == null
                || command.creatorRunId() <= 0
                || command.creatorStepId() == null
                || command.creatorStepId() <= 0
                || StrUtil.isBlank(command.creatorRequestKey())
                || command.creatorRequestKey().length() > 128
                || command.identity() == null
                || command.draft() == null
                || !Set.of("SCRATCH", "CONVERSATION", "CANVAS").contains(command.sourceMode())
                || command.authorizedSources() == null
                || command.authorizedSources().size() > 32) {
            throw new ServiceException(
                    Messages.get("error.application_core.skill.service.skill_authoring_storage_service.12"));
        }
        for (AuthoringSourceSnapshot source : command.authorizedSources()) {
            if (source == null
                    || StrUtil.isBlank(source.kind())
                    || source.kind().length() > 64
                    || StrUtil.isBlank(source.canonicalRefJson())
                    || source.canonicalRefJson().length() > 4096
                    || StrUtil.isBlank(source.contentRefDigest())
                    || !source.contentRefDigest().matches("[0-9a-f]{64}")) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.13"));
            }
            try {
                if (JSON.parseObject(source.canonicalRefJson()) == null) {
                    throw new ServiceException(
                            Messages.get("error.application_core.skill.service.skill_authoring_storage_service.13"));
                }
            } catch (RuntimeException error) {
                throw new ServiceException(
                        Messages.get("error.application_core.skill.service.skill_authoring_storage_service.13"));
            }
        }
    }

    public record AuthoringDraftCommand(
            Long ownerUserId,
            Long creatorRunId,
            Long creatorStepId,
            String creatorRequestKey,
            String operatorName,
            SkillAdminRequests.CreateRequest identity,
            SkillPackageAdminRequests.DraftSaveRequest draft,
            String sourceMode,
            List<AuthoringSourceSnapshot> authorizedSources) {}

    public record AuthoringSourceSnapshot(String kind, String canonicalRefJson, String contentRefDigest) {}

    public record AuthoringDraftReceipt(Long skillId, Long draftId, String draftDigest, String provenanceJson) {}
}
