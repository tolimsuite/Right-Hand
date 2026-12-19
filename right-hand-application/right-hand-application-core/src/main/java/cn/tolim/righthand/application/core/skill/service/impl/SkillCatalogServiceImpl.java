package cn.tolim.righthand.application.core.skill.service.impl;

import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.service.ISkillCatalogService;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeCapabilities;
import cn.tolim.righthand.application.core.skill.service.SkillRuntimeEntrypointReadinessService;
import cn.tolim.righthand.application.core.skill.vo.SkillCatalogVO;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Map;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class SkillCatalogServiceImpl implements ISkillCatalogService {
    private static final String NORMAL = "0";

    private final RightHandSkillMapper skillMapper;
    private final SkillRuntimeEntrypointReadinessService readinessService;
    private final SkillModelService skillModelService;

    @Override
    public List<SkillCatalogVO.Item> listEntrypoints() {
        if (SkillRuntimeCapabilities.CALLABLE_ENTRYPOINTS.isEmpty()) {
            return List.of();
        }
        List<RightHandSkill> candidates = skillMapper.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                .select(
                        RightHandSkill::getId,
                        RightHandSkill::getSkillCode,
                        RightHandSkill::getName,
                        RightHandSkill::getDescription,
                        RightHandSkill::getCapabilityDescription,
                        RightHandSkill::getIconUrl,
                        RightHandSkill::getOwnerType,
                        RightHandSkill::getVisibility,
                        RightHandSkill::getInvocationScope,
                        RightHandSkill::getCurrentVersionId,
                        RightHandSkill::getStatus,
                        RightHandSkill::getDelFlag)
                .eq(RightHandSkill::getVisibility, SkillRuntimeCapabilities.VISIBILITY_PUBLIC)
                .eq(RightHandSkill::getInvocationScope, SkillRuntimeCapabilities.SCOPE_ENTRYPOINT)
                .in(RightHandSkill::getSkillCode, SkillRuntimeCapabilities.CALLABLE_ENTRYPOINTS)
                .isNotNull(RightHandSkill::getCurrentVersionId)
                .eq(RightHandSkill::getStatus, NORMAL)
                .eq(RightHandSkill::getDelFlag, NORMAL)
                .orderByAsc(RightHandSkill::getId));
        if (candidates.isEmpty()) {
            return List.of();
        }
        Map<Long, SkillRuntimeEntrypointReadinessService.ReadyEntrypoint> ready =
                readinessService.findReady(candidates);
        if (ready.isEmpty()) {
            return List.of();
        }
        Map<Long, SkillModelService.CatalogProjection> modelProjections =
                skillModelService.catalogProjections(ready.entrySet().stream()
                        .collect(Collectors.toMap(
                                Map.Entry::getKey, entry -> entry.getValue().rootVersion(), (left, right) -> left)));
        return candidates.stream()
                .filter(skill -> ready.containsKey(skill.getId()))
                .map(skill ->
                        toItem(skill, ready.get(skill.getId()).rootVersion(), modelProjections.get(skill.getId())))
                .toList();
    }

    private SkillCatalogVO.Item toItem(
            RightHandSkill skill, RightHandSkillVersion version, SkillModelService.CatalogProjection models) {
        SkillRuntimeCapabilities.Descriptor descriptor = SkillRuntimeCapabilities.descriptor(skill.getSkillCode());
        SkillCatalogVO.Item item = new SkillCatalogVO.Item();
        item.setId(skill.getId());
        item.setSkillCode(skill.getSkillCode());
        item.setName(SkillRuntimeCapabilities.displayName(skill.getSkillCode(), skill.getName()));
        item.setDescription(skill.getDescription());
        item.setCapabilityDescription(skill.getCapabilityDescription());
        item.setIconUrl(skill.getIconUrl());
        item.setCapability(descriptor == null ? capability(version) : descriptor.capability());
        item.setOutputKind(descriptor == null ? SkillModelService.outputKind(version) : descriptor.outputKind());
        if (models != null) {
            item.setDefaultModelCode(models.defaultModelCode());
            item.setModels(models.models());
        }
        return item;
    }

    private String capability(RightHandSkillVersion version) {
        try {
            var definition = JSON.parseObject(version.getDefinitionJson());
            return definition == null ? null : definition.getString("capabilityCode");
        } catch (RuntimeException invalid) {
            return null;
        }
    }
}
