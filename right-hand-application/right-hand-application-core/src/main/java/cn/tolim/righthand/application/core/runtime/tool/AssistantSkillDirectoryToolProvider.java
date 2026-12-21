package cn.tolim.righthand.application.core.runtime.tool;

import cn.hutool.crypto.SecureUtil;
import cn.tolim.righthand.application.core.assistant.domain.RightHandAssistantSession;
import cn.tolim.righthand.application.core.assistant.mapper.RightHandAssistantSessionMapper;
import cn.tolim.righthand.application.core.runtime.domain.RightHandRuntimeRun;
import cn.tolim.righthand.application.core.runtime.mapper.AssistantSkillDirectoryMapper;
import cn.tolim.righthand.application.core.runtime.mapper.RightHandRuntimeRunMapper;
import cn.tolim.righthand.application.core.runtime.service.RuntimeToolRegistry;
import cn.tolim.righthand.support.exception.ServiceException;
import cn.tolim.righthand.support.i18n.Messages;
import com.alibaba.fastjson2.JSON;
import com.alibaba.fastjson2.JSONObject;
import com.baomidou.mybatisplus.core.toolkit.Wrappers;
import java.util.List;
import java.util.Objects;
import lombok.RequiredArgsConstructor;
import org.springframework.stereotype.Component;

@Component
@RequiredArgsConstructor
public class AssistantSkillDirectoryToolProvider implements RuntimeToolProvider {
    public static final String CODE = "right-hand.skill.directory";
    private static final String INPUT = """
            {"type":"object","additionalProperties":false,"properties":{
              "keyword":{"type":"string","maxLength":100},
              "pageNum":{"type":"integer","minimum":1,"maximum":1000},
              "pageSize":{"type":"integer","minimum":1,"maximum":20}
            }}
            """;
    private static final String OUTPUT = """
            {"type":"object","required":["items","pageNum","pageSize","hasMore"],"properties":{
              "items":{"type":"array","maxItems":20,"items":{"type":"object"}},
              "pageNum":{"type":"integer"},"pageSize":{"type":"integer"},"hasMore":{"type":"boolean"}
            },"additionalProperties":false}
            """;
    private final RightHandRuntimeRunMapper runs;
    private final RightHandAssistantSessionMapper sessions;
    private final AssistantSkillDirectoryMapper directory;

    public List<RuntimeToolRegistry.Descriptor> descriptors() {
        return List.of(new RuntimeToolRegistry.Descriptor(
                CODE,
                "1.0.0",
                SecureUtil.sha256(INPUT + "\n" + OUTPUT),
                "查询官方Skill目录",
                "仅在用户询问可用Skill或需要查找方法时分页读取名称与简介，不读正文；不要自动遍历所有页。选定后调用right-hand.skill.resolve-version及right-hand.skill.read-resource。编剧助手是平级智能体，不在此目录，不能互相调用。",
                INPUT,
                OUTPUT,
                "READ",
                false,
                "REQUEST_DIGEST",
                false,
                "REPLAY_SAFE",
                List.of("TEXT")));
    }

    @Override
    public OutputReferenceKind planningOutputReferenceKind(RuntimeToolRegistry.Descriptor descriptor) {
        return OutputReferenceKind.OBSERVATION;
    }

    public RuntimeToolAvailability availability(
            RuntimeToolAvailabilityContext context, RuntimeToolRegistry.Descriptor descriptor) {
        return context != null
                        && context.getUserId() != null
                        && context.getUserId() > 0
                        && "UNIVERSAL".equals(context.getModuleCode())
                ? RuntimeToolAvailability.enabled()
                : RuntimeToolAvailability.unavailable("UNIVERSAL_AGENT_REQUIRED");
    }

    public RuntimeToolResult execute(RuntimeToolInvocation invocation) {
        if (invocation == null
                || !CODE.equals(invocation.getToolCode())
                || invocation.getRunId() == null
                || invocation.getUserId() == null)
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.service.assistant_skill_directory_service.1"));
        JSONObject input = JSON.parseObject(invocation.getArgumentsJson());
        if (input == null)
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.service.assistant_skill_directory_service.2"));
        int page = input.containsKey("pageNum") ? input.getIntValue("pageNum") : 1;
        int size = input.containsKey("pageSize") ? input.getIntValue("pageSize") : 20;
        String keyword = input.getString("keyword");
        if (page < 1 || page > 1000 || size < 1 || size > 20 || keyword != null && keyword.length() > 100)
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.service.assistant_skill_directory_service.2"));
        RightHandRuntimeRun run = runs.selectOne(Wrappers.<RightHandRuntimeRun>lambdaQuery()
                .select(
                        RightHandRuntimeRun::getId,
                        RightHandRuntimeRun::getUserId,
                        RightHandRuntimeRun::getSessionId,
                        RightHandRuntimeRun::getVersionId,
                        RightHandRuntimeRun::getExecutorStrategy)
                .eq(RightHandRuntimeRun::getId, invocation.getRunId())
                .eq(RightHandRuntimeRun::getDelFlag, "0"));
        if (run == null
                || !Objects.equals(run.getUserId(), invocation.getUserId())
                || !"ASSISTANT_LOOP".equals(run.getExecutorStrategy()))
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.service.assistant_skill_directory_service.1"));
        RightHandAssistantSession session = sessions.selectOne(Wrappers.<RightHandAssistantSession>lambdaQuery()
                .select(
                        RightHandAssistantSession::getId,
                        RightHandAssistantSession::getUserId,
                        RightHandAssistantSession::getModuleCode)
                .eq(RightHandAssistantSession::getId, run.getSessionId())
                .eq(RightHandAssistantSession::getDelFlag, "0")
                .eq(RightHandAssistantSession::getSessionType, "ASSISTANT"));
        if (session == null
                || !Objects.equals(session.getUserId(), invocation.getUserId())
                || !"UNIVERSAL".equals(session.getModuleCode()))
            throw new ServiceException(
                    Messages.get("error.application_core.assistant.service.assistant_skill_directory_service.1"));
        keyword = keyword == null || keyword.isBlank()
                ? null
                : keyword.trim().replace("=", "==").replace("%", "=%").replace("_", "=_");
        var rows = directory.selectPage(
                run.getVersionId(),
                invocation.getUserId(),
                keyword,
                null,
                "OFFICIAL",
                false,
                (page - 1) * size,
                size + 1,
                null);
        JSONObject output = new JSONObject();
        output.put("items", rows.subList(0, Math.min(size, rows.size())));
        output.put("pageNum", page);
        output.put("pageSize", size);
        output.put("hasMore", rows.size() > size);
        return RuntimeToolResult.succeeded(output.toJSONString());
    }
}
