package cn.tolim.righthand.application.core.runtime.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroup;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroupMember;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMapper;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMemberMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentVersion;
import cn.tolim.righthand.application.core.runtime.dto.RuntimeCatalogRequests;
import cn.tolim.righthand.application.core.runtime.legacy.dto.LegacyRuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentVersionMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.application.core.skill.service.SkillModelService;
import cn.tolim.righthand.application.core.skill.vo.SkillCatalogVO;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.LinkedHashMap;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class RuntimeCatalogService {
    private static final String NORMAL = "0";
    private static final long MAX_MODEL_UNION_MEMBERS = 2000;
    private final RightHandBusinessGroupMapper groups;
    private final RightHandBusinessGroupMemberMapper members;
    private final RightHandSkillMapper skills;
    private final RightHandSkillVersionMapper skillVersions;
    private final RightHandRuntimeAgentMapper agents;
    private final RightHandRuntimeAgentVersionMapper agentVersions;
    private final SkillModelService modelService;

    public JSONObject groups(RuntimeCatalogRequests.GroupPage request, Long userId) {
        RuntimeCatalogRequests.GroupPage source = request == null ? new RuntimeCatalogRequests.GroupPage() : request;
        Long parentId = null;
        if (StrUtil.isNotBlank(source.getParentCode()))
            parentId = requireVisibleGroup(source.getParentCode(), userId).getId();
        Page<RightHandBusinessGroup> visible = groups.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandBusinessGroup>lambdaQuery()
                        .select(
                                RightHandBusinessGroup::getId, RightHandBusinessGroup::getGroupCode,
                                RightHandBusinessGroup::getParentId, RightHandBusinessGroup::getName,
                                RightHandBusinessGroup::getIconUrl, RightHandBusinessGroup::getDescription,
                                RightHandBusinessGroup::getSortOrder, RightHandBusinessGroup::getVisibility)
                        .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                        .eq(RightHandBusinessGroup::getStatus, NORMAL)
                        .eq(parentId != null, RightHandBusinessGroup::getParentId, parentId)
                        .and(q -> q.eq(RightHandBusinessGroup::getVisibility, "PUBLIC")
                                .or()
                                .eq(RightHandBusinessGroup::getOwnerUserId, userId))
                        .orderByAsc(RightHandBusinessGroup::getSortOrder)
                        .orderByAsc(RightHandBusinessGroup::getId));
        return page(visible.getRecords(), visible.getTotal());
    }

    public JSONObject memberPage(RuntimeCatalogRequests.MemberPage request, Long userId) {
        RightHandBusinessGroup group = requireVisibleGroup(request.getGroupCode(), userId);
        String accessible = "((member_type='SKILL' AND EXISTS (SELECT 1 FROM right_hand_skill s "
                + "JOIN right_hand_skill_version v ON v.id=s.current_version_id "
                + "WHERE s.id=right_hand_business_group_member.member_id AND s.status='0' "
                + "AND s.del_flag='0' AND s.invocation_scope='ENTRYPOINT' "
                + "AND (s.visibility='PUBLIC' OR s.owner_user_id={0}) "
                + "AND v.status='0' AND v.del_flag='0' AND v.executor_type='PROMPT')) "
                + "OR (member_type='AGENT' AND EXISTS (SELECT 1 FROM right_hand_runtime_agent a "
                + "JOIN right_hand_runtime_agent_version v ON v.id=a.current_version_id "
                + "WHERE a.id=right_hand_business_group_member.member_id AND a.agent_family='LEGACY_PLAN' "
                + "AND a.status='0' "
                + "AND a.del_flag='0' AND (a.visibility='PUBLIC' OR a.owner_user_id={0}) "
                + "AND v.status='0' AND v.del_flag='0')))";
        Page<RightHandBusinessGroupMember> rows = members.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .select(
                                RightHandBusinessGroupMember::getMemberType,
                                RightHandBusinessGroupMember::getMemberId,
                                RightHandBusinessGroupMember::getSortOrder,
                                RightHandBusinessGroupMember::getId)
                        .eq(RightHandBusinessGroupMember::getGroupId, group.getId())
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                        .apply(accessible, userId)
                        .orderByAsc(RightHandBusinessGroupMember::getSortOrder)
                        .orderByAsc(RightHandBusinessGroupMember::getId));
        return page(visibleMembers(group, userId, rows.getRecords()), rows.getTotal());
    }

    public JSONObject modelPage(RuntimeCatalogRequests.ModelPage request, Long userId) {
        RightHandBusinessGroup group = requireVisibleGroup(request.getGroupCode(), userId);
        long memberCount = members.selectCount(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                .eq(RightHandBusinessGroupMember::getGroupId, group.getId())
                .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL));
        if (memberCount > MAX_MODEL_UNION_MEMBERS)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_catalog_service.1"), 409);
        List<JSONObject> visible = visibleMembers(group, userId);
        Map<String, JSONObject> union = new LinkedHashMap<>();
        for (JSONObject member : visible) {
            String code = member.getString("memberCode");
            for (SkillCatalogVO.ModelItem model : member.getList("models", SkillCatalogVO.ModelItem.class)) {
                JSONObject entry = union.computeIfAbsent(model.getModelCode(), ignored -> {
                    JSONObject item = new JSONObject();
                    item.put("model", model);
                    item.put("memberCodes", new ArrayList<String>());
                    return item;
                });
                @SuppressWarnings("unchecked")
                List<String> codes = (List<String>) entry.get("memberCodes");
                codes.add(code);
            }
        }
        return page(new ArrayList<>(union.values()), request.getPageNum(), request.getPageSize());
    }

    private RightHandBusinessGroup requireVisibleGroup(String code, Long userId) {
        RightHandBusinessGroup group = groups
                .selectList(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                        .eq(RightHandBusinessGroup::getGroupCode, code)
                        .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                        .eq(RightHandBusinessGroup::getStatus, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (group == null
                || !("PUBLIC".equals(group.getVisibility()) || Objects.equals(group.getOwnerUserId(), userId)))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.service.runtime_catalog_service.2"));
        return group;
    }

    private List<JSONObject> visibleMembers(RightHandBusinessGroup group, Long userId) {
        List<RightHandBusinessGroupMember> rows =
                members.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .select(
                                RightHandBusinessGroupMember::getMemberType, RightHandBusinessGroupMember::getMemberId,
                                RightHandBusinessGroupMember::getSortOrder, RightHandBusinessGroupMember::getId)
                        .eq(RightHandBusinessGroupMember::getGroupId, group.getId())
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                        .orderByAsc(RightHandBusinessGroupMember::getSortOrder)
                        .orderByAsc(RightHandBusinessGroupMember::getId));
        return visibleMembers(group, userId, rows);
    }

    private List<JSONObject> visibleMembers(
            RightHandBusinessGroup group, Long userId, List<RightHandBusinessGroupMember> rows) {
        if (rows.isEmpty()) return List.of();
        Map<Long, RightHandSkill> skillMap = loadSkills(rows, userId);
        Map<Long, RightHandRuntimeAgent> agentMap = loadAgents(rows, userId);
        Map<Long, RightHandSkillVersion> skillVersionMap = loadSkillVersions(skillMap.values());
        Map<Long, RightHandRuntimeAgentVersion> agentVersionMap = loadAgentVersions(agentMap.values());
        Map<Long, SkillModelService.CatalogProjection> skillModels = projections(skillVersionMap);
        Map<Long, SkillModelService.CatalogProjection> agentModels = agentProjections(agentVersionMap);
        List<JSONObject> result = new ArrayList<>();
        for (RightHandBusinessGroupMember row : rows) {
            JSONObject item = new JSONObject();
            if ("SKILL".equals(row.getMemberType())) {
                RightHandSkill skill = skillMap.get(row.getMemberId());
                if (skill == null) continue;
                RightHandSkillVersion version = skillVersionMap.get(skill.getId());
                SkillModelService.CatalogProjection projection = skillModels.get(skill.getId());
                if (version == null || projection == null) continue;
                item.put("memberCode", skill.getSkillCode());
                item.put("name", skill.getName());
                item.put("description", skill.getDescription());
                item.put("iconUrl", skill.getIconUrl());
                item.put("outputKind", SkillModelService.outputKind(version));
                item.put("versionCode", version.getVersionCode());
                item.put("versionId", version.getId());
                item.put("defaultModelCode", projection.defaultModelCode());
                item.put("models", projection.models());
            } else {
                RightHandRuntimeAgent agent = agentMap.get(row.getMemberId());
                if (agent == null) continue;
                RightHandRuntimeAgentVersion version = agentVersionMap.get(agent.getId());
                SkillModelService.CatalogProjection projection = agentModels.get(agent.getId());
                if (version == null || projection == null) continue;
                item.put("memberCode", agent.getAgentCode());
                item.put("name", agent.getName());
                item.put("description", agent.getDescription());
                item.put("iconUrl", agent.getIconUrl());
                item.put(
                        "outputKind",
                        JSON.parseObject(version.getDefinitionJson()).getString("outputKind"));
                item.put("versionCode", version.getVersionCode());
                item.put("versionId", version.getId());
                item.put("defaultModelCode", projection.defaultModelCode());
                item.put("models", projection.models());
            }
            item.put("memberType", row.getMemberType());
            item.put("memberId", row.getMemberId());
            item.put("groupCode", group.getGroupCode());
            item.put("sortOrder", row.getSortOrder());
            result.add(item);
        }
        return result;
    }

    private Map<Long, RightHandSkill> loadSkills(List<RightHandBusinessGroupMember> rows, Long userId) {
        List<Long> ids = rows.stream()
                .filter(row -> "SKILL".equals(row.getMemberType()))
                .map(RightHandBusinessGroupMember::getMemberId)
                .distinct()
                .toList();
        if (ids.isEmpty()) return Map.of();
        return skills
                .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                        .select(
                                RightHandSkill::getId,
                                RightHandSkill::getSkillCode,
                                RightHandSkill::getName,
                                RightHandSkill::getDescription,
                                RightHandSkill::getIconUrl,
                                RightHandSkill::getVisibility,
                                RightHandSkill::getOwnerUserId,
                                RightHandSkill::getCurrentVersionId)
                        .in(RightHandSkill::getId, ids)
                        .eq(RightHandSkill::getInvocationScope, "ENTRYPOINT")
                        .eq(RightHandSkill::getStatus, NORMAL)
                        .eq(RightHandSkill::getDelFlag, NORMAL)
                        .isNotNull(RightHandSkill::getCurrentVersionId)
                        .and(q -> q.eq(RightHandSkill::getVisibility, "PUBLIC")
                                .or()
                                .eq(RightHandSkill::getOwnerUserId, userId)))
                .stream()
                .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
    }

    private Map<Long, RightHandRuntimeAgent> loadAgents(List<RightHandBusinessGroupMember> rows, Long userId) {
        List<Long> ids = rows.stream()
                .filter(row -> "AGENT".equals(row.getMemberType()))
                .map(RightHandBusinessGroupMember::getMemberId)
                .distinct()
                .toList();
        if (ids.isEmpty()) return Map.of();
        return agents
                .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                        .select(
                                RightHandRuntimeAgent::getId,
                                RightHandRuntimeAgent::getAgentCode,
                                RightHandRuntimeAgent::getName,
                                RightHandRuntimeAgent::getDescription,
                                RightHandRuntimeAgent::getIconUrl,
                                RightHandRuntimeAgent::getVisibility,
                                RightHandRuntimeAgent::getOwnerUserId,
                                RightHandRuntimeAgent::getAgentFamily,
                                RightHandRuntimeAgent::getCurrentVersionId)
                        .in(RightHandRuntimeAgent::getId, ids)
                        .eq(RightHandRuntimeAgent::getAgentFamily, LegacyRuntimeAgentRequests.LEGACY_PLAN)
                        .eq(RightHandRuntimeAgent::getStatus, NORMAL)
                        .eq(RightHandRuntimeAgent::getDelFlag, NORMAL)
                        .isNotNull(RightHandRuntimeAgent::getCurrentVersionId)
                        .and(q -> q.eq(RightHandRuntimeAgent::getVisibility, "PUBLIC")
                                .or()
                                .eq(RightHandRuntimeAgent::getOwnerUserId, userId)))
                .stream()
                .collect(Collectors.toMap(RightHandRuntimeAgent::getId, Function.identity()));
    }

    private Map<Long, RightHandSkillVersion> loadSkillVersions(java.util.Collection<RightHandSkill> identities) {
        Set<Long> ids =
                identities.stream().map(RightHandSkill::getCurrentVersionId).collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        Map<Long, RightHandSkillVersion> byId = skillVersions
                .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                        .select(
                                RightHandSkillVersion::getId,
                                RightHandSkillVersion::getSkillId,
                                RightHandSkillVersion::getVersionCode,
                                RightHandSkillVersion::getModelCode,
                                RightHandSkillVersion::getModelConfigJson,
                                RightHandSkillVersion::getDefinitionJson,
                                RightHandSkillVersion::getExecutorType)
                        .in(RightHandSkillVersion::getId, ids)
                        .eq(RightHandSkillVersion::getStatus, NORMAL)
                        .eq(RightHandSkillVersion::getDelFlag, NORMAL))
                .stream()
                .filter(version -> "PROMPT".equals(version.getExecutorType()))
                .collect(Collectors.toMap(RightHandSkillVersion::getId, Function.identity()));
        return identities.stream()
                .filter(skill -> byId.containsKey(skill.getCurrentVersionId()))
                .collect(Collectors.toMap(RightHandSkill::getId, skill -> byId.get(skill.getCurrentVersionId())));
    }

    private Map<Long, RightHandRuntimeAgentVersion> loadAgentVersions(
            java.util.Collection<RightHandRuntimeAgent> identities) {
        Set<Long> ids = identities.stream()
                .map(RightHandRuntimeAgent::getCurrentVersionId)
                .collect(Collectors.toSet());
        if (ids.isEmpty()) return Map.of();
        Map<Long, RightHandRuntimeAgentVersion> byId = agentVersions
                .selectList(Wrappers.<RightHandRuntimeAgentVersion>lambdaQuery()
                        .select(
                                RightHandRuntimeAgentVersion::getId,
                                RightHandRuntimeAgentVersion::getAgentId,
                                RightHandRuntimeAgentVersion::getVersionCode,
                                RightHandRuntimeAgentVersion::getModelConfigJson,
                                RightHandRuntimeAgentVersion::getDefinitionJson)
                        .in(RightHandRuntimeAgentVersion::getId, ids)
                        .eq(RightHandRuntimeAgentVersion::getStatus, NORMAL)
                        .eq(RightHandRuntimeAgentVersion::getDelFlag, NORMAL))
                .stream()
                .filter(RuntimeCatalogService::isLegacyDefinition)
                .collect(Collectors.toMap(RightHandRuntimeAgentVersion::getId, Function.identity()));
        return identities.stream()
                .filter(agent -> byId.containsKey(agent.getCurrentVersionId()))
                .collect(
                        Collectors.toMap(RightHandRuntimeAgent::getId, agent -> byId.get(agent.getCurrentVersionId())));
    }

    private Map<Long, SkillModelService.CatalogProjection> projections(Map<Long, RightHandSkillVersion> versions) {
        if (versions.isEmpty()) return Map.of();
        Map<Long, SkillModelService.CatalogProjection> result = new LinkedHashMap<>();
        List<Map.Entry<Long, RightHandSkillVersion>> entries = new ArrayList<>(versions.entrySet());
        for (int i = 0; i < entries.size(); i += 100) {
            Map<Long, RightHandSkillVersion> batch = entries.subList(i, Math.min(i + 100, entries.size())).stream()
                    .collect(Collectors.toMap(Map.Entry::getKey, Map.Entry::getValue));
            result.putAll(modelService.catalogProjections(batch));
        }
        return result;
    }

    private static boolean isLegacyDefinition(RightHandRuntimeAgentVersion version) {
        try {
            JSONObject definition = JSON.parseObject(version.getDefinitionJson());
            String executorType = definition == null ? null : definition.getString("executorType");
            return Set.of("MODEL_PLAN", "SKILL_ORCHESTRATOR").contains(executorType)
                    && StrUtil.isBlank(definition.getString("protocolVersion"));
        } catch (RuntimeException invalid) {
            return false;
        }
    }

    private Map<Long, SkillModelService.CatalogProjection> agentProjections(
            Map<Long, RightHandRuntimeAgentVersion> versions) {
        Map<Long, RightHandSkillVersion> pseudo = new LinkedHashMap<>();
        versions.forEach((id, version) -> {
            RightHandSkillVersion value = new RightHandSkillVersion();
            value.setModelConfigJson(version.getModelConfigJson());
            value.setDefinitionJson(version.getDefinitionJson());
            pseudo.put(id, value);
        });
        return projections(pseudo);
    }

    private static <T> JSONObject page(List<T> source, int pageNum, int pageSize) {
        int from = (int) Math.min(source.size(), (long) (pageNum - 1) * pageSize);
        int to = Math.min(source.size(), from + pageSize);
        JSONObject result = new JSONObject();
        result.put("total", source.size());
        result.put("data", source.subList(from, to));
        return result;
    }

    private static <T> JSONObject page(List<T> records, long total) {
        JSONObject result = new JSONObject();
        result.put("total", total);
        result.put("data", records);
        return result;
    }
}
