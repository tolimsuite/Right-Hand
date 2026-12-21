package cn.tolim.righthand.application.core.assistant.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.assistant.error.AssistantServiceException;
import cn.tolim.righthand.application.core.assistant.vo.AssistantViews.SkillOption;
import cn.tolim.righthand.application.core.runtime.assistant.AssistantLoopBinding;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentSkillRef;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentToolRef;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentSkillRefMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentToolRefMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeEntrypointReadinessService;
import cn.tolim.righthand.support.i18n.Messages;
import com.baomidou.mybatisplus.core.conditions.query.LambdaQueryWrapper;
import jakarta.annotation.Resource;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.extern.slf4j.Slf4j;
import org.springframework.http.HttpStatus;
import org.springframework.stereotype.Service;

@Service
@Slf4j
public class AssistantSkillSelectionService {
    @Resource
    private RightHandRuntimeAgentSkillRefMapper references;

    @Resource
    private RightHandSkillMapper skills;

    @Resource
    private SkillRuntimeEntrypointReadinessService readiness;

    @Resource
    private RightHandRuntimeAgentToolRefMapper toolReferences;

    @Resource
    private RuntimeToolRegistry tools;

    @Resource
    private AssistantImageSkillInvocationResolver imageSkills;

    public List<SkillOption> available(AssistantLoopBinding binding, Long userId) {
        if (!"UNIVERSAL".equals(binding.getModuleCode())) return List.of();
        List<RightHandRuntimeAgentSkillRef> refs =
                references.selectList(new LambdaQueryWrapper<RightHandRuntimeAgentSkillRef>()
                        .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, binding.getAgentVersionId())
                        .orderByAsc(RightHandRuntimeAgentSkillRef::getSkillCode));
        Map<Long, RightHandSkill> identities = refs.isEmpty()
                ? Map.of()
                : skills
                        .selectBatchIds(refs.stream()
                                .map(RightHandRuntimeAgentSkillRef::getSkillId)
                                .toList())
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<String, SkillOption> result = new LinkedHashMap<>();
        for (RightHandRuntimeAgentSkillRef ref : refs) {
            RightHandSkill identity = identities.get(ref.getSkillId());
            if (identity == null || !ref.getSkillCode().equals(identity.getSkillCode())) continue;
            try {
                var ready = readiness.requireReadyMethod(identity, ref.getSkillVersionId(), ref.getPackageDigest());
                if (!"TEXT".equals(SkillModelService.outputKind(ready.rootVersion()))) continue;
                result.put(
                        ref.getSkillCode(),
                        new SkillOption(
                                ref.getSkillCode(),
                                identity.getName(),
                                identity.getDescription(),
                                String.valueOf(ref.getSkillVersionId()),
                                ref.getPackageDigest(),
                                "TEXT",
                                "SKILL"));
            } catch (RuntimeException unavailable) {
            }
        }
        if (userId != null && userId > 0) {
            List<RightHandSkill> owned = skills.selectList(new LambdaQueryWrapper<RightHandSkill>()
                    .eq(RightHandSkill::getOwnerType, "USER")
                    .eq(RightHandSkill::getOwnerUserId, userId)
                    .in(RightHandSkill::getVisibility, List.of("PRIVATE", "PUBLIC"))
                    .eq(RightHandSkill::getInvocationScope, "ENTRYPOINT")
                    .eq(RightHandSkill::getStatus, "0")
                    .eq(RightHandSkill::getDelFlag, "0")
                    .isNotNull(RightHandSkill::getCurrentVersionId)
                    .orderByAsc(RightHandSkill::getSkillCode)
                    .last("LIMIT 101"));
            if (owned.size() > 100)
                throw new AssistantServiceException(
                        HttpStatus.CONFLICT.value(),
                        "ASSISTANT_USER_SKILL_CATALOG_TOO_LARGE",
                        Messages.get("error.application_core.assistant.service.assistant_skill_selection_service.1"),
                        Map.of("limit", 100));
            for (RightHandSkill identity : owned) {
                if (result.containsKey(identity.getSkillCode())) continue;
                try {
                    var ready = readiness.requireReadyMethod(identity, identity.getCurrentVersionId(), userId, false);
                    if (!"TEXT".equals(SkillModelService.outputKind(ready.rootVersion()))) continue;
                    result.put(
                            identity.getSkillCode(),
                            new SkillOption(
                                    identity.getSkillCode(),
                                    identity.getName(),
                                    identity.getDescription(),
                                    String.valueOf(ready.rootVersion().getId()),
                                    ready.rootVersion().getPackageDigest(),
                                    "TEXT",
                                    "SKILL"));
                } catch (RuntimeException unavailable) {
                }
            }
        }
        if (hasPinnedImageTool(binding)) {
            for (AssistantImageSkillInvocationResolver.ImageCatalogEntry entry :
                    imageSkills.availableCatalogEntries(userId)) {
                result.put(
                        entry.code(),
                        new SkillOption(
                                entry.code(),
                                entry.name(),
                                entry.description(),
                                String.valueOf(entry.versionId()),
                                entry.packageDigest(),
                                AssistantImageSkillInvocationResolver.OUTPUT_KIND,
                                AssistantImageSkillInvocationResolver.EXECUTION_ROUTE));
            }
        }
        return List.copyOf(result.values());
    }

    private boolean hasPinnedImageTool(AssistantLoopBinding binding) {
        RuntimeToolRegistry.Descriptor descriptor;
        try {
            descriptor = tools.require(AssistantImageSkillInvocationResolver.TOOL_CODE);
        } catch (RuntimeException unavailable) {
            return false;
        }
        RightHandRuntimeAgentToolRef ref = toolReferences
                .selectList(new LambdaQueryWrapper<RightHandRuntimeAgentToolRef>()
                        .eq(RightHandRuntimeAgentToolRef::getAgentVersionId, binding.getAgentVersionId())
                        .eq(RightHandRuntimeAgentToolRef::getToolCode, AssistantImageSkillInvocationResolver.TOOL_CODE)
                        .last("LIMIT 1"))
                .stream()
                .findFirst()
                .orElse(null);
        return ref != null
                && descriptor.contractVersion().equals(ref.getContractVersion())
                && descriptor.schemaDigest().equals(ref.getSchemaDigest());
    }

    public SkillOption requireSelection(AssistantLoopBinding binding, String code, Long userId) {
        if (StrUtil.isBlank(code)) return null;
        if ("UNIVERSAL".equals(binding.getModuleCode())) {
            RightHandRuntimeAgentSkillRef ref =
                    references.selectOne(new LambdaQueryWrapper<RightHandRuntimeAgentSkillRef>()
                            .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, binding.getAgentVersionId())
                            .eq(RightHandRuntimeAgentSkillRef::getSkillCode, code));
            RightHandSkill identity = skills.selectOne(new LambdaQueryWrapper<RightHandSkill>()
                    .eq(RightHandSkill::getSkillCode, code)
                    .eq(RightHandSkill::getDelFlag, "0"));
            if (identity != null) {
                try {
                    var ready = ref != null && java.util.Objects.equals(ref.getSkillId(), identity.getId())
                            ? readiness.requireReadyMethod(identity, ref.getSkillVersionId(), ref.getPackageDigest())
                            : "USER".equals(identity.getOwnerType())
                                            && java.util.Objects.equals(userId, identity.getOwnerUserId())
                                    ? readiness.requireReadyMethod(
                                            identity, identity.getCurrentVersionId(), userId, false)
                                    : null;
                    if (ready != null && "TEXT".equals(SkillModelService.outputKind(ready.rootVersion())))
                        return new SkillOption(
                                code,
                                identity.getName(),
                                identity.getDescription(),
                                String.valueOf(ready.rootVersion().getId()),
                                ready.rootVersion().getPackageDigest(),
                                "TEXT",
                                "SKILL");
                } catch (RuntimeException unavailable) {
                }
                if ("ENTRYPOINT".equals(identity.getInvocationScope()) && hasPinnedImageTool(binding)) {
                    var image = imageSkills.findSelection(userId, identity);
                    if (image != null)
                        return new SkillOption(
                                code,
                                image.name(),
                                image.description(),
                                String.valueOf(image.versionId()),
                                image.packageDigest(),
                                AssistantImageSkillInvocationResolver.OUTPUT_KIND,
                                AssistantImageSkillInvocationResolver.EXECUTION_ROUTE);
                }
            }
        }
        log.warn(Messages.get(
                "log.application_core.assistant.service.assistant_skill_selection_service.1",
                binding.getAgentVersionId(),
                binding.getModuleCode(),
                code));
        throw new AssistantServiceException(
                HttpStatus.UNPROCESSABLE_ENTITY.value(),
                "ASSISTANT_SKILL_UNAVAILABLE",
                Messages.get("error.application_core.assistant.service.assistant_skill_selection_service.2"),
                Map.of("skillCode", code));
    }
}
