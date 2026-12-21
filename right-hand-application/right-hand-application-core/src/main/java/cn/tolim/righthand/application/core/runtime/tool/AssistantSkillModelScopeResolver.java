package cn.tolim.righthand.application.core.runtime.tool;

import cn.tolim.righthand.application.core.runtime.mapper.AssistantSkillDirectoryMapper;
import cn.tolim.righthand.application.core.skill.domain.RightHandSkillVersion;
import cn.tolim.righthand.application.core.skill.mapper.RightHandSkillVersionMapper;
import cn.tolim.righthand.application.core.skill.service.SkillModelConfiguration;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.baomidou.mybatisplus.core.conditions.query.QueryWrapper;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AssistantSkillModelScopeResolver {
    private final AssistantSkillDirectoryMapper directory;
    private final RightHandSkillVersionMapper versions;

    public record Scope(SkillModelConfiguration configuration, String capabilityCode) {}

    public Scope resolve(
            Long agentVersionId,
            Long userId,
            String moduleCode,
            String code,
            String expectedVersionId,
            String expectedDigest,
            String transport) {
        cn.tolim.righthand.application.core.assistant.service.AssistantEntryTransport.require(transport);
        if (agentVersionId == null
                || userId == null
                || userId <= 0
                || code == null
                || code.isBlank()
                || code.length() > 64)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.assistant_skill_model_scope_resolver.1"));
        var items = directory.selectPage(
                agentVersionId,
                userId,
                null,
                code,
                "OFFICIAL",
                "CANVAS".equals(transport) && "UNIVERSAL".equals(moduleCode),
                0,
                2,
                null);
        if (items.size() != 1)
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.assistant_skill_model_scope_resolver.2"));
        var item = items.get(0);
        if (expectedVersionId != null
                && (!Objects.equals(expectedVersionId, item.getVersionId())
                        || !Objects.equals(expectedDigest, item.getPackageDigest())))
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.assistant_skill_model_scope_resolver.3"));
        var version = versions.selectOne(new QueryWrapper<RightHandSkillVersion>()
                .select(
                        "id",
                        "model_code",
                        "model_config_json",
                        "jsonb_build_object('capabilityCode', definition_json::jsonb -> 'capabilityCode') AS definition_json")
                .eq("id", Long.valueOf(item.getVersionId()))
                .eq("package_digest", item.getPackageDigest())
                .eq("status", "0")
                .eq("del_flag", "0"));
        var configuration = SkillModelConfiguration.from(version);
        if (!configuration.isValid())
            throw new ServiceException(
                    Messages.get("error.application_core.runtime.tool.assistant_skill_model_scope_resolver.4"));
        var definition = JSON.parseObject(version.getDefinitionJson());
        String capability = definition == null ? null : definition.getString("capabilityCode");
        return new Scope(configuration, capability == null || capability.isBlank() ? null : capability.trim());
    }
}
