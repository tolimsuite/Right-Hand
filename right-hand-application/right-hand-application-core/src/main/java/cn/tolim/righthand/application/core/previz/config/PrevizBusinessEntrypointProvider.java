package cn.tolim.righthand.application.core.previz.config;

import cn.tolim.righthand.application.core.businessscene.BusinessEntrypointProvider;
import cn.tolim.righthand.application.core.runtime.domain.*;
import cn.tolim.righthand.application.core.runtime.mapper.*;
import cn.tolim.righthand.application.core.skill.domain.*;
import cn.tolim.righthand.application.core.skill.mapper.*;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.*;
import org.springframework.stereotype.Component;

@Component
public class PrevizBusinessEntrypointProvider implements BusinessEntrypointProvider {
    private final RightHandRuntimeAgentMapper agents;
    private final RightHandRuntimeAgentVersionMapper versions;
    private final RightHandRuntimeAgentSkillRefMapper refs;
    private final RightHandSkillMapper skills;
    private final RightHandSkillVersionMapper skillVersions;
    private final cn.tolim.righthand.application.core.runtime.service.RuntimeAgentVersionLoader loader;
    private final cn.tolim.righthand.application.core.skill.service.SkillRuntimeEntrypointReadinessService readiness;
    private final cn.tolim.righthand.application.core.runtime.service.RuntimeAgentAdminService administration;
    private final RightHandRuntimeModuleAgentBindingMapper modules;
    private final cn.tolim.righthand.application.core.runtime.service.RuntimeAgentAdminAudit audit;

    public PrevizBusinessEntrypointProvider(
            RightHandRuntimeAgentMapper agents,
            RightHandRuntimeAgentVersionMapper versions,
            RightHandRuntimeAgentSkillRefMapper refs,
            RightHandSkillMapper skills,
            RightHandSkillVersionMapper skillVersions,
            cn.tolim.righthand.application.core.runtime.service.RuntimeAgentVersionLoader loader,
            cn.tolim.righthand.application.core.skill.service.SkillRuntimeEntrypointReadinessService readiness,
            cn.tolim.righthand.application.core.runtime.service.RuntimeAgentAdminService administration,
            RightHandRuntimeModuleAgentBindingMapper modules,
            cn.tolim.righthand.application.core.runtime.service.RuntimeAgentAdminAudit audit) {
        this.agents = agents;
        this.versions = versions;
        this.refs = refs;
        this.skills = skills;
        this.skillVersions = skillVersions;
        this.loader = loader;
        this.readiness = readiness;
        this.administration = administration;
        this.modules = modules;
        this.audit = audit;
    }

    public void activate(String scene, List<Selection> selections, String actor) {
        String module = scene.toUpperCase(Locale.ROOT);
        var current = modules
                .selectList(Wrappers.<RightHandRuntimeModuleAgentBinding>lambdaQuery()
                        .eq(RightHandRuntimeModuleAgentBinding::getModuleCode, module)
                        .last("LIMIT 1 FOR UPDATE"))
                .stream()
                .findFirst()
                .orElse(null);
        if (selections.isEmpty()) {
            if (current != null && "ACTIVE".equals(current.getStatus())) {
                current.setStatus("INACTIVE");
                current.setBindingRevision(current.getBindingRevision() + 1);
                current.setUpdateBy(actor);
                current.setUpdateTime(new Date());
                modules.updateById(current);
                audit.record(
                        "scene-binding/deactivate", current.getRuntimeAgentId(), current.getActiveVersionId(), actor);
                loader.refreshAfterCommit(current.getRuntimeAgentId());
            }
            return;
        }
        var chosen = selections.stream()
                .filter(s -> s.defaultEntry() && "AGENT".equals(s.reference().kind()))
                .map(Selection::reference)
                .findFirst()
                .orElseThrow(() -> new ServiceException(
                        Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.1"),
                        400));
        var descriptor = resolve(scene, chosen);
        var version = agentVersion(scene, chosen);
        for (var selection : selections)
            if ("SKILL".equals(selection.reference().kind())
                    && !descriptor.dependencies().contains(selection.reference()))
                throw new ServiceException(
                        Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.2"),
                        409);
        if (current != null
                && "ACTIVE".equals(current.getStatus())
                && "0".equals(current.getDelFlag())
                && version.getAgentId().equals(current.getRuntimeAgentId())
                && version.getId().equals(current.getActiveVersionId())) return;
        var request = new cn.tolim.righthand.application.core.runtime.dto.RuntimeAgentRequests.ModuleBindingActivate();
        request.setModuleCode(module);
        request.setAgentId(version.getAgentId());
        request.setVersionId(version.getId());
        request.setExpectedBindingRevision(
                current != null && "ACTIVE".equals(current.getStatus()) && "0".equals(current.getDelFlag())
                        ? current.getBindingRevision()
                        : 0L);
        administration.activateModuleBinding(request, actor);
    }

    public String code() {
        return "runtime-package";
    }

    private boolean supports(String scene, RightHandRuntimeAgentVersion version) {
        var schema = JSON.parseObject(version.getInputSchemaJson());
        if (schema == null) return false;
        var properties = schema.getJSONObject("properties");
        var run = properties == null ? null : properties.getJSONObject("run");
        var fields = run == null ? null : run.getJSONObject("properties");
        var module = fields == null ? null : fields.getJSONObject("moduleCode");
        var allowed = module == null ? null : module.getJSONArray("enum");
        return allowed != null && allowed.contains(scene.toUpperCase(Locale.ROOT));
    }

    private RightHandRuntimeAgentVersion agentVersion(String scene, Reference reference) {
        var version = versions.selectById(Long.valueOf(reference.versionId()));
        var agent = version == null ? null : agents.selectById(version.getAgentId());
        if (agent == null
                || !reference.code().equals(agent.getAgentCode())
                || !"0".equals(agent.getStatus())
                || !"0".equals(agent.getDelFlag())
                || !"PLATFORM".equals(agent.getOwnerType())
                || !"PUBLIC".equals(agent.getVisibility())
                || !"0".equals(version.getStatus())
                || !"0".equals(version.getDelFlag())
                || !"FROZEN".equals(version.getPublishStatus())
                || !supports(scene, version))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.3"), 409);
        return loader.load(version);
    }

    public List<Descriptor> options(String scene) {
        var result = new LinkedHashMap<Reference, Descriptor>();
        var active = agents.selectList(Wrappers.<RightHandRuntimeAgent>lambdaQuery()
                .eq(RightHandRuntimeAgent::getOwnerType, "PLATFORM")
                .eq(RightHandRuntimeAgent::getVisibility, "PUBLIC")
                .eq(RightHandRuntimeAgent::getStatus, "0")
                .eq(RightHandRuntimeAgent::getDelFlag, "0")
                .isNotNull(RightHandRuntimeAgent::getCurrentVersionId)
                .orderByAsc(RightHandRuntimeAgent::getId));
        for (var agent : active) {
            var reference = new Reference("AGENT", agent.getAgentCode(), String.valueOf(agent.getCurrentVersionId()));
            try {
                var descriptor = resolve(scene, reference);
                result.put(reference, descriptor);
                for (var child : descriptor.dependencies()) {
                    var skill = skillDescriptor(child);
                    result.putIfAbsent(child, skill);
                }
            } catch (ServiceException unavailable) {
            }
        }
        return List.copyOf(result.values());
    }

    public Descriptor resolve(String scene, Reference reference) {
        if ("SKILL".equals(reference.kind())) {
            var parents = refs.selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                    .eq(RightHandRuntimeAgentSkillRef::getSkillVersionId, Long.valueOf(reference.versionId()))
                    .eq(RightHandRuntimeAgentSkillRef::getSkillCode, reference.code()));
            for (var ref : parents) {
                var version = versions.selectById(ref.getAgentVersionId());
                if (version == null) continue;
                var agent = agents.selectById(version.getAgentId());
                if (agent == null) continue;
                try {
                    agentVersion(scene, new Reference("AGENT", agent.getAgentCode(), String.valueOf(version.getId())));
                    return skillDescriptor(reference);
                } catch (ServiceException unavailable) {
                }
            }
            throw new ServiceException(
                    Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.4"), 409);
        }
        if (!"AGENT".equals(reference.kind()))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.5"), 400);
        var version = agentVersion(scene, reference);
        var agent = agents.selectById(version.getAgentId());
        var dependencies = refs
                .selectList(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                        .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, version.getId())
                        .orderByAsc(RightHandRuntimeAgentSkillRef::getId))
                .stream()
                .map(ref -> new Reference("SKILL", ref.getSkillCode(), String.valueOf(ref.getSkillVersionId())))
                .toList();
        for (var dependency : dependencies) {
            var child = skillDescriptor(dependency);
            var fixed = refs.selectOne(Wrappers.<RightHandRuntimeAgentSkillRef>lambdaQuery()
                    .eq(RightHandRuntimeAgentSkillRef::getAgentVersionId, version.getId())
                    .eq(RightHandRuntimeAgentSkillRef::getSkillCode, dependency.code()));
            if (fixed == null || !fixed.getPackageDigest().equals(child.packageDigest()))
                throw new ServiceException(
                        Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.6"),
                        409);
        }
        return descriptor(
                reference, agent.getName(), version.getPackageDigest(), version.getModelConfigJson(), dependencies);
    }

    private Descriptor skillDescriptor(Reference reference) {
        var version = skillVersions.selectById(Long.valueOf(reference.versionId()));
        var skill = version == null ? null : skills.selectById(version.getSkillId());
        if (skill == null
                || !reference.code().equals(skill.getSkillCode())
                || !"PLATFORM".equals(skill.getOwnerType())
                || !"PUBLIC".equals(skill.getVisibility())
                || !"0".equals(skill.getStatus())
                || !"0".equals(skill.getDelFlag())
                || !"0".equals(version.getStatus())
                || !"0".equals(version.getDelFlag())
                || !"PUBLISHED".equals(version.getPublishStatus()))
            throw new ServiceException(
                    Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.7"), 409);
        readiness.requireReadyMethod(skill, version.getId(), version.getPackageDigest());
        return descriptor(
                reference, skill.getName(), version.getPackageDigest(), version.getModelConfigJson(), List.of());
    }

    private Descriptor descriptor(
            Reference ref, String name, String digest, String modelJson, List<Reference> dependencies) {
        JSONObject model = JSON.parseObject(modelJson);
        var codes = model == null ? null : model.getList("selectableModelCodes", String.class);
        if (codes == null || codes.isEmpty())
            throw new ServiceException(
                    Messages.get("error.application_core.previz.config.previz_business_entrypoint_provider.8"), 409);
        return new Descriptor(ref, name, digest, model.getString("defaultModelCode"), List.copyOf(codes), dependencies);
    }
}
