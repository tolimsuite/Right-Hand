package cn.tolim.righthand.application.core.canvas.publication.service;

import cn.tolim.righthand.application.core.platform.domain.RightHandAgent;
import cn.tolim.righthand.application.core.platform.mapper.RightHandAgentMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkill;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillMapper;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSONArray;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.*;
import java.util.stream.Collectors;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Service;

@Service
@RequiredArgsConstructor
public class CanvasPublicationCapabilityPolicy {
    private final RightHandAgentMapper agents;
    private final RightHandSkillMapper skills;
    private final RightHandSkillVersionMapper versions;

    public void requirePortable(JSONArray objects) {
        Map<String, String> agentNodes = new LinkedHashMap<>(), skillNodes = new LinkedHashMap<>();
        for (Object raw : objects) {
            JSONObject object = (JSONObject) raw;
            if (!"NODE".equals(object.getString("objectType"))) continue;
            JSONObject content = object.getJSONObject("content"), metadata = content.getJSONObject("metadata");
            JSONObject studio = metadata == null ? null : metadata.getJSONObject("studioData");
            if (studio == null) continue;
            String title = Objects.toString(content.getString("title"), object.getString("objectId"));
            reference(studio, "composerAgentCode", title, agentNodes);
            reference(studio, "composerSkillId", title, skillNodes);
        }
        Set<String> publicAgents = agentNodes.isEmpty()
                ? Set.of()
                : agents
                        .selectList(Wrappers.<RightHandAgent>lambdaQuery()
                                .select(RightHandAgent::getAgentCode)
                                .in(RightHandAgent::getAgentCode, agentNodes.keySet())
                                .eq(RightHandAgent::getStatus, 1)
                                .eq(RightHandAgent::getDelFlag, "0"))
                        .stream()
                        .map(RightHandAgent::getAgentCode)
                        .collect(Collectors.toSet());
        for (var entry : agentNodes.entrySet())
            if (!publicAgents.contains(entry.getKey())) unavailable(entry.getValue(), "智能体", entry.getKey());
        if (skillNodes.isEmpty()) return;
        List<RightHandSkill> identities = skills.selectList(Wrappers.<RightHandSkill>lambdaQuery()
                .select(RightHandSkill::getId, RightHandSkill::getSkillCode, RightHandSkill::getCurrentVersionId)
                .in(RightHandSkill::getSkillCode, skillNodes.keySet())
                .eq(RightHandSkill::getVisibility, "PUBLIC")
                .eq(RightHandSkill::getInvocationScope, "ENTRYPOINT")
                .eq(RightHandSkill::getStatus, "0")
                .eq(RightHandSkill::getDelFlag, "0")
                .isNotNull(RightHandSkill::getCurrentVersionId));
        Set<Long> currentIds =
                identities.stream().map(RightHandSkill::getCurrentVersionId).collect(Collectors.toSet());
        Map<Long, Long> publicVersions = currentIds.isEmpty()
                ? Map.of()
                : versions
                        .selectList(Wrappers.<RightHandSkillVersion>lambdaQuery()
                                .select(RightHandSkillVersion::getId, RightHandSkillVersion::getSkillId)
                                .in(RightHandSkillVersion::getId, currentIds)
                                .eq(RightHandSkillVersion::getVisibility, "PUBLIC")
                                .eq(RightHandSkillVersion::getInvocationScope, "ENTRYPOINT")
                                .eq(RightHandSkillVersion::getPublishStatus, "PUBLISHED")
                                .eq(RightHandSkillVersion::getStatus, "0")
                                .eq(RightHandSkillVersion::getDelFlag, "0"))
                        .stream()
                        .collect(Collectors.toMap(RightHandSkillVersion::getId, RightHandSkillVersion::getSkillId));
        Set<String> publicSkills = identities.stream()
                .filter(skill -> Objects.equals(skill.getId(), publicVersions.get(skill.getCurrentVersionId())))
                .map(RightHandSkill::getSkillCode)
                .collect(Collectors.toSet());
        for (var entry : skillNodes.entrySet())
            if (!publicSkills.contains(entry.getKey())) unavailable(entry.getValue(), "Skill", entry.getKey());
    }

    private static void reference(JSONObject studio, String key, String title, Map<String, String> references) {
        Object value = studio.get(key);
        if (value == null || value instanceof String text && text.isBlank()) return;
        if (!(value instanceof String code))
            throw new ServiceException(
                    Messages.get(
                            "error.application_core.canvas.publication.service.canvas_publication_capability_policy.1"),
                    400);
        references.putIfAbsent(code, title);
    }

    private static void unavailable(String title, String kind, String code) {
        throw new ServiceException(
                Messages.get(
                        "error.application_core.canvas.publication.service.canvas_publication_capability_policy.2"),
                400);
    }
}
