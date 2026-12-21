package cn.tolim.righthand.application.core.businessgroup.service;

import cn.hutool.core.util.StrUtil;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroup;
import cn.tolim.righthand.application.core.businessgroup.domain.RightHandBusinessGroupMember;
import cn.tolim.righthand.application.core.businessgroup.dto.BusinessGroupRequests;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMapper;
import cn.tolim.righthand.application.core.businessgroup.mapper.RightHandBusinessGroupMemberMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgent;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeAgentVersion;
import cn.tolim.righthand.application.core.runtime.legacy.dto.LegacyRuntimeAgentRequests;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeAgentVersionMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeReferenceErrors;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import cn.tolim.righthand.support.result.ApiErrorDetails.DependencyReference;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import com.baomidou.mybatisplus.extension.plugins.pagination.Page;
import java.util.ArrayList;
import java.util.Date;
import java.util.List;
import java.util.Map;
import java.util.Objects;
import java.util.Set;
import java.util.function.Function;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.dao.DuplicateKeyException;
import org.springframework.stereotype.Service;
import org.springframework.transaction.annotation.Transactional;

@Service
@RequiredArgsConstructor
public class BusinessGroupService {
    private static final String NORMAL = "0";
    private final RightHandBusinessGroupMapper groupMapper;
    private final RightHandBusinessGroupMemberMapper memberMapper;
    private final RightHandSkillMapper skillMapper;
    private final RightHandRuntimeAgentMapper agentMapper;
    private final RightHandSkillVersionMapper skillVersionMapper;
    private final RightHandRuntimeAgentVersionMapper agentVersionMapper;

    public Page<RightHandBusinessGroup> page(BusinessGroupRequests.Page request) {
        BusinessGroupRequests.Page source = request == null ? new BusinessGroupRequests.Page() : request;
        Long parentId = null;
        if (StrUtil.isNotBlank(source.getParentCode())) {
            parentId = requireGroupCode(source.getParentCode()).getId();
        }
        return groupMapper.selectPage(
                new Page<>(source.getPageNum(), source.getPageSize()),
                Wrappers.<RightHandBusinessGroup>lambdaQuery()
                        .select(
                                RightHandBusinessGroup::getId, RightHandBusinessGroup::getGroupCode,
                                RightHandBusinessGroup::getParentId, RightHandBusinessGroup::getName,
                                RightHandBusinessGroup::getIconUrl, RightHandBusinessGroup::getDescription,
                                RightHandBusinessGroup::getSortOrder, RightHandBusinessGroup::getVisibility,
                                RightHandBusinessGroup::getStatus, RightHandBusinessGroup::getOwnerUserId)
                        .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                        .eq(parentId != null, RightHandBusinessGroup::getParentId, parentId)
                        .eq(Boolean.TRUE.equals(source.getEnabledOnly()), RightHandBusinessGroup::getStatus, NORMAL)
                        .and(
                                StrUtil.isNotBlank(source.getKeyword()),
                                q -> q.like(RightHandBusinessGroup::getName, source.getKeyword())
                                        .or()
                                        .like(RightHandBusinessGroup::getGroupCode, source.getKeyword()))
                        .orderByAsc(RightHandBusinessGroup::getSortOrder)
                        .orderByAsc(RightHandBusinessGroup::getId));
    }

    public RightHandBusinessGroup requireGroupCode(String groupCode) {
        RightHandBusinessGroup group = groupMapper
                .selectList(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                        .eq(RightHandBusinessGroup::getGroupCode, groupCode)
                        .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                        .last("limit 1"))
                .stream()
                .findFirst()
                .orElse(null);
        if (group == null)
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.1"));
        return group;
    }

    public RightHandBusinessGroup requireGroup(Long id) {
        RightHandBusinessGroup group = groupMapper.selectById(id);
        if (group == null || !NORMAL.equals(group.getDelFlag()))
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.1"));
        return group;
    }

    @Transactional(rollbackFor = Exception.class)
    public RightHandBusinessGroup save(BusinessGroupRequests.Save request, Long operatorId, String operator) {
        RightHandBusinessGroup existing = request.getId() == null
                ? null
                : groupMapper
                        .selectList(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                                .eq(RightHandBusinessGroup::getId, request.getId())
                                .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                                .last("FOR UPDATE"))
                        .stream()
                        .findFirst()
                        .orElse(null);
        if (request.getId() != null && existing == null)
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.1"));
        if (existing != null && !Objects.equals(existing.getGroupCode(), request.getGroupCode())) {
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.2"));
        }
        if (request.getParentId() != null) {
            if (Objects.equals(request.getParentId(), request.getId()))
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.3"));
            RightHandBusinessGroup parent = requireGroup(request.getParentId());
            if (existing != null) {
                Long ancestorId = parent.getId();
                for (int depth = 0; ancestorId != null && depth < 32; depth++) {
                    if (Objects.equals(ancestorId, existing.getId()))
                        throw new ServiceException(
                                Messages.get("error.application_core.businessgroup.service.business_group_service.4"));
                    RightHandBusinessGroup ancestor = groupMapper.selectById(ancestorId);
                    ancestorId = ancestor == null ? null : ancestor.getParentId();
                    if (depth == 31 && ancestorId != null)
                        throw new ServiceException(
                                Messages.get("error.application_core.businessgroup.service.business_group_service.5"));
                }
            }
        }
        if (existing != null && NORMAL.equals(existing.getStatus()) && !NORMAL.equals(request.getStatus())) {}
        RightHandBusinessGroup value = existing == null ? new RightHandBusinessGroup() : existing;
        value.setGroupCode(request.getGroupCode());
        value.setParentId(request.getParentId());
        value.setName(StrUtil.trim(request.getName()));
        value.setIconUrl(StrUtil.trim(request.getIconUrl()));
        value.setDescription(StrUtil.trim(request.getDescription()));
        value.setSortOrder(request.getSortOrder());
        value.setVisibility(request.getVisibility());
        value.setStatus(request.getStatus());
        value.setDelFlag(NORMAL);
        value.setUpdateBy(operator);
        value.setUpdateTime(new Date());
        if (existing == null) {
            value.setOwnerUserId(operatorId);
            value.setCreateBy(operator);
            value.setCreateTime(new Date());
            try {
                groupMapper.insert(value);
            } catch (DuplicateKeyException error) {
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.6"));
            }
        } else if (groupMapper.updateById(value) != 1) {
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.7"));
        }
        return value;
    }

    @Transactional(rollbackFor = Exception.class)
    public void remove(Long id, String operator) {
        RightHandBusinessGroup group = groupMapper
                .selectList(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                        .eq(RightHandBusinessGroup::getId, id)
                        .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (group == null)
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.1"));
        long children = groupMapper.selectCount(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                .eq(RightHandBusinessGroup::getParentId, id)
                .eq(RightHandBusinessGroup::getDelFlag, NORMAL));
        long members = memberMapper.selectCount(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                .eq(RightHandBusinessGroupMember::getGroupId, id)
                .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL));
        if (children > 0 || members > 0) {
            List<DependencyReference> references = new ArrayList<>();
            for (RightHandBusinessGroup child : groupMapper.selectList(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                    .select(
                            RightHandBusinessGroup::getId,
                            RightHandBusinessGroup::getGroupCode,
                            RightHandBusinessGroup::getName)
                    .eq(RightHandBusinessGroup::getParentId, id)
                    .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                    .orderByAsc(RightHandBusinessGroup::getId)
                    .last("limit 50"))) {
                references.add(RuntimeReferenceErrors.reference(
                        "BUSINESS_GROUP",
                        child.getId(),
                        child.getGroupCode(),
                        child.getName(),
                        null,
                        "PARENT_GROUP",
                        "right-hand/businessGroup/index"));
            }
            int remaining = 50 - references.size();
            if (remaining > 0)
                for (RightHandBusinessGroupMember member :
                        memberMapper.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                                .eq(RightHandBusinessGroupMember::getGroupId, id)
                                .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                                .orderByAsc(RightHandBusinessGroupMember::getId)
                                .last("limit " + remaining))) {
                    if ("SKILL".equals(member.getMemberType())) {
                        RightHandSkill skill = skillMapper.selectById(member.getMemberId());
                        references.add(RuntimeReferenceErrors.reference(
                                "SKILL",
                                member.getMemberId(),
                                skill == null ? null : skill.getSkillCode(),
                                skill == null ? null : skill.getName(),
                                null,
                                "GROUP_MEMBER",
                                "right-hand/businessGroup/index"));
                    } else {
                        RightHandRuntimeAgent agent = agentMapper.selectById(member.getMemberId());
                        references.add(RuntimeReferenceErrors.reference(
                                "AGENT",
                                member.getMemberId(),
                                agent == null ? null : agent.getAgentCode(),
                                agent == null ? null : agent.getName(),
                                null,
                                "GROUP_MEMBER",
                                "right-hand/businessGroup/index"));
                    }
                }
            RuntimeReferenceErrors.reject(references, children + members);
        }
        group.setDelFlag("1");
        group.setStatus("1");
        group.setUpdateBy(operator);
        group.setUpdateTime(new Date());
        groupMapper.updateById(group);
    }

    public Page<JSONObject> members(BusinessGroupRequests.MemberPage request) {
        requireGroup(request.getGroupId());
        Page<RightHandBusinessGroupMember> rows = memberMapper.selectPage(
                new Page<>(request.getPageNum(), request.getPageSize()),
                Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .eq(RightHandBusinessGroupMember::getGroupId, request.getGroupId())
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                        .orderByAsc(RightHandBusinessGroupMember::getSortOrder)
                        .orderByAsc(RightHandBusinessGroupMember::getId));
        List<Long> skillIds = rows.getRecords().stream()
                .filter(row -> "SKILL".equals(row.getMemberType()))
                .map(RightHandBusinessGroupMember::getMemberId)
                .distinct()
                .toList();
        List<Long> agentIds = rows.getRecords().stream()
                .filter(row -> "AGENT".equals(row.getMemberType()))
                .map(RightHandBusinessGroupMember::getMemberId)
                .distinct()
                .toList();
        Map<Long, RightHandSkill> skills = skillIds.isEmpty()
                ? Map.of()
                : skillMapper
                        .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                                .select(
                                        RightHandSkill::getId,
                                        RightHandSkill::getSkillCode,
                                        RightHandSkill::getName,
                                        RightHandSkill::getStatus,
                                        RightHandSkill::getCurrentVersionId)
                                .in(RightHandSkill::getId, skillIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkill::getId, Function.identity()));
        Map<Long, RightHandRuntimeAgent> agents = agentIds.isEmpty()
                ? Map.of()
                : agentMapper
                        .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                                .select(
                                        RightHandRuntimeAgent::getId,
                                        RightHandRuntimeAgent::getAgentCode,
                                        RightHandRuntimeAgent::getName,
                                        RightHandRuntimeAgent::getStatus,
                                        RightHandRuntimeAgent::getCurrentVersionId)
                                .in(RightHandRuntimeAgent::getId, agentIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandRuntimeAgent::getId, Function.identity()));
        Set<Long> skillVersionIds = skills.values().stream()
                .map(RightHandSkill::getCurrentVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Set<Long> agentVersionIds = agents.values().stream()
                .map(RightHandRuntimeAgent::getCurrentVersionId)
                .filter(Objects::nonNull)
                .collect(Collectors.toSet());
        Map<Long, String> skillVersionCodes = skillVersionIds.isEmpty()
                ? Map.of()
                : skillVersionMapper
                        .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                .select(RightHandSkillVersion::getId, RightHandSkillVersion::getVersionCode)
                                .in(RightHandSkillVersion::getId, skillVersionIds))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkillVersion::getId, RightHandSkillVersion::getVersionCode));
        Map<Long, String> agentVersionCodes = agentVersionIds.isEmpty()
                ? Map.of()
                : agentVersionMapper
                        .selectList(Wrappers.<RightHandRuntimeAgentVersion>lambdaQuery()
                                .select(
                                        RightHandRuntimeAgentVersion::getId,
                                        RightHandRuntimeAgentVersion::getVersionCode)
                                .in(RightHandRuntimeAgentVersion::getId, agentVersionIds))
                        .stream()
                        .collect(Collectors.toMap(
                                RightHandRuntimeAgentVersion::getId, RightHandRuntimeAgentVersion::getVersionCode));
        Page<JSONObject> result = new Page<>(request.getPageNum(), request.getPageSize(), rows.getTotal());
        result.setRecords(rows.getRecords().stream()
                .map(row -> {
                    JSONObject item = JSON.parseObject(JSON.toJSONString(row));
                    if ("SKILL".equals(row.getMemberType())) {
                        RightHandSkill skill = skills.get(row.getMemberId());
                        item.put("memberName", skill == null ? null : skill.getName());
                        item.put("memberCode", skill == null ? null : skill.getSkillCode());
                        item.put("memberStatus", skill == null ? "MISSING" : skill.getStatus());
                        Long currentVersionId = skill == null ? null : skill.getCurrentVersionId();
                        item.put(
                                "currentVersionCode",
                                currentVersionId == null ? null : skillVersionCodes.get(currentVersionId));
                    } else {
                        RightHandRuntimeAgent agent = agents.get(row.getMemberId());
                        item.put("memberName", agent == null ? null : agent.getName());
                        item.put("memberCode", agent == null ? null : agent.getAgentCode());
                        item.put("memberStatus", agent == null ? "MISSING" : agent.getStatus());
                        Long currentVersionId = agent == null ? null : agent.getCurrentVersionId();
                        item.put(
                                "currentVersionCode",
                                currentVersionId == null ? null : agentVersionCodes.get(currentVersionId));
                    }
                    return item;
                })
                .toList());
        return result;
    }

    @Transactional(rollbackFor = Exception.class)
    public RightHandBusinessGroupMember saveMember(BusinessGroupRequests.MemberSave request, String operator) {
        RightHandBusinessGroup writableGroup = groupMapper
                .selectList(Wrappers.<RightHandBusinessGroup>lambdaQuery()
                        .eq(RightHandBusinessGroup::getId, request.getGroupId())
                        .eq(RightHandBusinessGroup::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (writableGroup == null)
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.1"));
        if ("SKILL".equals(request.getMemberType())) {
            RightHandSkill skill = skillMapper
                    .selectList(Wrappers.<RightHandSkill>lambdaQuery()
                            .eq(RightHandSkill::getId, request.getMemberId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (skill == null || !NORMAL.equals(skill.getDelFlag()))
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.8"));
            if (skill.getCurrentVersionId() != null) {
                RightHandSkillVersion version = skillVersionMapper.selectById(skill.getCurrentVersionId());
                if (version != null)
                    assertGroupSchema(
                            request.getGroupId(),
                            skill.getId(),
                            version.getInputSchemaJson(),
                            version.getOutputSchemaJson());
            }
        } else {
            RightHandRuntimeAgent agent = agentMapper
                    .selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                            .eq(RightHandRuntimeAgent::getId, request.getMemberId())
                            .last("FOR UPDATE"))
                    .stream()
                    .findFirst()
                    .orElse(null);
            if (agent == null || !NORMAL.equals(agent.getDelFlag()))
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.9"));
            if (!LegacyRuntimeAgentRequests.LEGACY_PLAN.equals(agent.getAgentFamily()))
                throw new ServiceException("AGENT_FAMILY_MISMATCH", 409);
        }
        RightHandBusinessGroupMember member = memberMapper
                .selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .eq(RightHandBusinessGroupMember::getGroupId, request.getGroupId())
                        .eq(RightHandBusinessGroupMember::getMemberType, request.getMemberType())
                        .eq(RightHandBusinessGroupMember::getMemberId, request.getMemberId())
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (member == null) {
            member = new RightHandBusinessGroupMember();
            member.setGroupId(request.getGroupId());
            member.setMemberType(request.getMemberType());
            member.setMemberId(request.getMemberId());
            member.setCreateBy(operator);
            member.setCreateTime(new Date());
        }
        member.setSortOrder(request.getSortOrder());
        member.setDelFlag(NORMAL);
        member.setUpdateBy(operator);
        member.setUpdateTime(new Date());
        try {
            if (member.getId() == null) memberMapper.insert(member);
            else memberMapper.updateById(member);
        } catch (DuplicateKeyException error) {
            throw new ServiceException(
                    Messages.get("error.application_core.businessgroup.service.business_group_service.10"));
        }
        return member;
    }

    @Transactional(rollbackFor = Exception.class)
    public void removeMember(BusinessGroupRequests.MemberRemove request, String operator) {
        RightHandBusinessGroupMember member = memberMapper
                .selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .eq(RightHandBusinessGroupMember::getGroupId, request.getGroupId())
                        .eq(RightHandBusinessGroupMember::getMemberType, request.getMemberType())
                        .eq(RightHandBusinessGroupMember::getMemberId, request.getMemberId())
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                        .last("FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (member == null) return;
        member.setDelFlag("1");
        member.setUpdateBy(operator);
        member.setUpdateTime(new Date());
        memberMapper.updateById(member);
    }

    public List<RightHandBusinessGroupMember> activeMemberRows(Long groupId) {
        return memberMapper.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                .eq(RightHandBusinessGroupMember::getGroupId, groupId)
                .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                .orderByAsc(RightHandBusinessGroupMember::getSortOrder)
                .orderByAsc(RightHandBusinessGroupMember::getId));
    }

    public void assertSkillSchemaCompatible(Long skillId, String inputSchema, String outputSchema) {
        for (RightHandBusinessGroupMember membership :
                memberMapper.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .eq(RightHandBusinessGroupMember::getMemberType, "SKILL")
                        .eq(RightHandBusinessGroupMember::getMemberId, skillId)
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL))) {
            assertGroupSchema(membership.getGroupId(), skillId, inputSchema, outputSchema);
        }
    }

    private void assertGroupSchema(Long groupId, Long skillId, String inputSchema, String outputSchema) {
        List<RightHandBusinessGroupMember> peers =
                memberMapper.selectList(Wrappers.<RightHandBusinessGroupMember>lambdaQuery()
                        .eq(RightHandBusinessGroupMember::getGroupId, groupId)
                        .eq(RightHandBusinessGroupMember::getMemberType, "SKILL")
                        .eq(RightHandBusinessGroupMember::getDelFlag, NORMAL)
                        .ne(RightHandBusinessGroupMember::getMemberId, skillId));
        if (peers.isEmpty()) return;
        List<Long> peerIds = peers.stream()
                .map(RightHandBusinessGroupMember::getMemberId)
                .distinct()
                .toList();
        for (RightHandSkill peer : skillMapper.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                .in(RightHandSkill::getId, peerIds)
                .eq(RightHandSkill::getDelFlag, NORMAL))) {
            if (peer.getCurrentVersionId() == null) continue;
            RightHandSkillVersion version = skillVersionMapper.selectById(peer.getCurrentVersionId());
            if (version == null || !NORMAL.equals(version.getDelFlag())) continue;
            if (!Objects.equals(schema(inputSchema), schema(version.getInputSchemaJson()))
                    || !Objects.equals(schema(outputSchema), schema(version.getOutputSchemaJson()))) {
                throw new ServiceException(
                        Messages.get("error.application_core.businessgroup.service.business_group_service.11"));
            }
        }
    }

    private Object schema(String source) {
        var contract = JSON.parseObject(StrUtil.blankToDefault(source, "{}"));
        contract.remove("examples");
        if ("STRUCTURED".equals(contract.getString("x-right-hand-input-mode"))) {
            contract.remove("x-right-hand-input-mode");
        }
        return contract;
    }
}
